"""SkillForge photo-to-video provider gateway.

Provider API keys stay on the server. This service deliberately does not retry
an accepted/ambiguous generation request: that could create duplicate paid jobs.
"""
from __future__ import annotations

import base64
import os
import re
from typing import Any, Literal

import requests
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

app = FastAPI(title="SkillForge Video Gateway", version="1.0.0")
TIMEOUT = (15, 90)
PROVIDERS = ("kling", "runway", "luma")


class GenerateRequest(BaseModel):
    provider: Literal["auto", "kling", "runway", "luma"] = "auto"
    model: str | None = None
    prompt: str = Field(min_length=3, max_length=6000)
    image_base64: str = Field(min_length=32)
    mime_type: Literal["image/jpeg", "image/png", "image/webp"] = "image/jpeg"
    aspect_ratio: Literal["9:16", "16:9"] = "9:16"
    duration_seconds: int = Field(default=10, ge=3, le=15)
    resolution: Literal["720p", "1080p"] = "720p"


def _secret(provider: str) -> str:
    return os.getenv(f"{provider.upper()}_API_KEY", "").strip()


def _configured_providers() -> list[str]:
    configured = [p.strip().lower() for p in os.getenv(
        "SKILLFORGE_VIDEO_PROVIDER_ORDER", "kling,runway,luma"
    ).split(",")]
    return [p for p in configured if p in PROVIDERS and _secret(p)]


def _auth(authorization: str | None) -> None:
    expected = os.getenv("SKILLFORGE_BACKEND_TOKEN", "").strip()
    if not expected:
        raise HTTPException(503, "Backend sin SKILLFORGE_BACKEND_TOKEN configurado.")
    if not authorization or authorization != f"Bearer {expected}":
        raise HTTPException(401, "No autorizado.")


def _image_data_uri(req: GenerateRequest) -> str:
    raw = req.image_base64.strip()
    if raw.startswith("data:"):
        return raw
    try:
        decoded = base64.b64decode(raw, validate=True)
    except Exception as exc:
        raise HTTPException(400, "La fotografía no contiene Base64 válido.") from exc
    if not decoded or len(decoded) > 20 * 1024 * 1024:
        raise HTTPException(413, "La imagen debe pesar menos de 20 MB.")
    return f"data:{req.mime_type};base64,{raw}"


def _post(url: str, key: str, payload: dict[str, Any], headers: dict[str, str] | None = None) -> dict:
    request_headers = {"Authorization": f"Bearer {key}", "Content-Type": "application/json"}
    request_headers.update(headers or {})
    try:
        response = requests.post(url, json=payload, headers=request_headers, timeout=TIMEOUT)
        response.raise_for_status()
        return response.json()
    except requests.HTTPError as exc:
        detail = exc.response.text[:1200] if exc.response is not None else str(exc)
        code = exc.response.status_code if exc.response is not None else 502
        raise HTTPException(code if 400 <= code < 500 else 502, f"Proveedor rechazó la solicitud: {detail}") from exc
    except requests.RequestException as exc:
        # Do not try a second provider after an ambiguous network timeout.
        raise HTTPException(502, f"No se pudo confirmar la respuesta del proveedor: {exc}") from exc


def _create_kling(req: GenerateRequest) -> dict:
    key = _secret("kling")
    model = req.model or "kling-3.0"
    if not re.fullmatch(r"kling-[a-zA-Z0-9.-]+", model):
        raise HTTPException(400, "Modelo Kling no válido.")
    duration = min(max(req.duration_seconds, 5), 15)
    payload = {
        "contents": [
            {"type": "prompt", "text": req.prompt + " Preserve the reference subject identity, face, age, hairstyle and clothing."},
            {"type": "first_frame", "url": _image_data_uri(req)},
        ],
        "settings": {
            "resolution": req.resolution,
            "duration": duration,
            "audio": "off",
            "multi_shot": False,
        },
        "options": {"watermark_info": {"enabled": False}},
    }
    data = _post(f"https://api-singapore.klingai.com/image-to-video/{model}", key, payload)
    task = data.get("data") or {}
    task_id = task.get("id")
    if not task_id:
        raise HTTPException(502, "Kling no devolvió un identificador de tarea.")
    return {"provider": "kling", "task_id": str(task_id), "status": task.get("status", "submitted"), "model": model}


def _create_runway(req: GenerateRequest) -> dict:
    key = _secret("runway")
    model = req.model or "gen4_turbo"
    payload = {
        "promptImage": _image_data_uri(req),
        "promptText": req.prompt + " Preserve the reference subject identity, face, age, hairstyle and clothing.",
        "model": model,
        "ratio": "768:1280" if req.aspect_ratio == "9:16" else "1280:768",
        "duration": 10 if req.duration_seconds >= 8 else 5,
    }
    data = _post(
        "https://api.dev.runwayml.com/v1/image_to_video",
        key,
        payload,
        {"X-Runway-Version": "2024-11-06"},
    )
    task_id = data.get("id")
    if not task_id:
        raise HTTPException(502, "Runway no devolvió un identificador de tarea.")
    return {"provider": "runway", "task_id": str(task_id), "status": data.get("status", "PENDING"), "model": model}


def _create_luma(req: GenerateRequest) -> dict:
    key = _secret("luma")
    model = req.model or "ray-3.2"
    seconds = "10s" if req.duration_seconds >= 8 else "5s"
    payload = {
        "prompt": req.prompt + " Preserve the reference subject identity, face, age, hairstyle and clothing.",
        "model": model,
        "type": "video",
        "aspect_ratio": req.aspect_ratio,
        "resolution": req.resolution,
        "video": {"duration": seconds, "start_frame": {
            "data": req.image_base64.split(",", 1)[-1],
            "media_type": req.mime_type,
        }},
    }
    data = _post("https://agents.lumalabs.ai/v1/generations", key, payload)
    task_id = data.get("id")
    if not task_id:
        raise HTTPException(502, "Luma no devolvió un identificador de generación.")
    return {"provider": "luma", "task_id": str(task_id), "status": data.get("state", "queued"), "model": model}


@app.get("/health")
def health() -> dict:
    return {
        "service": "skillforge-video-gateway",
        "configured_providers": _configured_providers(),
        "auto_selection": "first configured provider in SKILLFORGE_VIDEO_PROVIDER_ORDER",
    }


@app.get("/api/video/providers")
def providers(authorization: str | None = Header(default=None)) -> dict:
    _auth(authorization)
    configured = _configured_providers()
    return {"providers": [{"id": p, "ready": True} for p in configured], "auto": configured[0] if configured else None}


@app.post("/api/video/generate")
def generate(req: GenerateRequest, authorization: str | None = Header(default=None)) -> dict:
    _auth(authorization)
    if len(req.image_base64) > 28 * 1024 * 1024:
        raise HTTPException(413, "Imagen demasiado grande; máximo 20 MB en Base64.")
    creators = {"kling": _create_kling, "runway": _create_runway, "luma": _create_luma}
    if req.provider == "auto":
        configured = _configured_providers()
        if not configured:
            raise HTTPException(503, "No hay proveedores de video configurados en el servidor.")
        last_rejection: HTTPException | None = None
        for candidate in configured:
            try:
                return {"ok": True, **creators[candidate](req)}
            except HTTPException as exc:
                # A provider may be skipped only when it explicitly rejected the
                # request before accepting a task. Never retry after timeouts/5xx:
                # an upstream task may exist and a retry could double-charge.
                if exc.status_code in (401, 402, 403, 429):
                    last_rejection = exc
                    continue
                raise
        detail = last_rejection.detail if last_rejection else "No hay proveedores disponibles."
        raise HTTPException(503, f"Ningún proveedor pudo aceptar la solicitud: {detail}")
    selected = req.provider
    if not _secret(selected):
        raise HTTPException(503, f"Falta configurar {selected.upper()}_API_KEY en el servidor.")
    return {"ok": True, **creators[selected](req)}


@app.get("/api/video/tasks/{provider}/{task_id}")
def get_task(provider: Literal["kling", "runway", "luma"], task_id: str,
             authorization: str | None = Header(default=None)) -> dict:
    _auth(authorization)
    key = _secret(provider)
    if not key:
        raise HTTPException(503, f"Falta configurar {provider.upper()}_API_KEY en el servidor.")
    try:
        if provider == "kling":
            response = requests.get(
                "https://api-singapore.klingai.com/tasks",
                params={"task_ids": task_id},
                headers={"Authorization": f"Bearer {key}"},
                timeout=TIMEOUT,
            )
            response.raise_for_status()
            data = response.json().get("data") or []
            item = data[0] if isinstance(data, list) and data else {}
            outputs = item.get("outputs") or []
            video_url = next((x.get("url") for x in outputs if x.get("type") == "video"), None)
            state = item.get("status", "unknown")
            return {"provider": provider, "task_id": task_id, "status": state, "video_url": video_url, "error": item.get("message")}
        if provider == "runway":
            response = requests.get(
                f"https://api.dev.runwayml.com/v1/tasks/{task_id}",
                headers={"Authorization": f"Bearer {key}", "X-Runway-Version": "2024-11-06"},
                timeout=TIMEOUT,
            )
            response.raise_for_status()
            item = response.json()
            output = item.get("output") or []
            video_url = output[0] if output and isinstance(output[0], str) else None
            return {"provider": provider, "task_id": task_id, "status": item.get("status", "unknown"), "video_url": video_url, "error": item.get("failure")}
        response = requests.get(
            f"https://agents.lumalabs.ai/v1/generations/{task_id}",
            headers={"Authorization": f"Bearer {key}"},
            timeout=TIMEOUT,
        )
        response.raise_for_status()
        item = response.json()
        output = item.get("output") or []
        video_url = next((x.get("url") for x in output if x.get("type") == "video"), None)
        return {"provider": provider, "task_id": task_id, "status": item.get("state", "unknown"), "video_url": video_url, "error": item.get("failure_reason")}
    except requests.HTTPError as exc:
        detail = exc.response.text[:1200] if exc.response is not None else str(exc)
        code = exc.response.status_code if exc.response is not None else 502
        raise HTTPException(code if 400 <= code < 500 else 502, f"Error consultando {provider}: {detail}") from exc
    except requests.RequestException as exc:
        raise HTTPException(502, f"No se pudo consultar la tarea: {exc}") from exc
