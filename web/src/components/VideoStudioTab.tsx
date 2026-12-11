import React, { useState, useRef } from 'react';
import {
  Film,
  Camera,
  Upload,
  Play,
  Pause,
  RotateCcw,
  Download,
  Share2,
  Sparkles,
  Sliders
} from 'lucide-react';
import { VIDEO_MODELS, MOTION_PRESETS } from '../data/catalog';
import { GeneratedVideoClip, VideoGenerationModel, AspectRatio, VideoResolution } from '../types';
import { generatePhotoToVideo } from '../services/geminiService';
import { downloadFileFromUrl } from '../services/downloadService';
import { shareOrCopy } from '../services/shareService';

interface VideoStudioTabProps {
  onNotify: (msg: string) => void;
  initialPrompt?: string;
}

export const VideoStudioTab: React.FC<VideoStudioTabProps> = ({ onNotify, initialPrompt }) => {
  const [photoUrl, setPhotoUrl] = useState<string | null>(null);
  const [prompt, setPrompt] = useState(initialPrompt || 'Zoom cinematográfico suave hacia el sujeto con luz cálida de atardecer');
  const [model, setModel] = useState<VideoGenerationModel>('veo-3.0-generate-001');
  const [aspectRatio, setAspectRatio] = useState<AspectRatio>('16:9');
  const [duration, setDuration] = useState<number>(6);
  const [resolution, setResolution] = useState<VideoResolution>('720p');
  const [generating, setGenerating] = useState(false);
  const [progress, setProgress] = useState(0);
  const [statusMsg, setStatusMsg] = useState('');
  const [generatedClip, setGeneratedClip] = useState<GeneratedVideoClip | null>(null);
  const [sessionClips, setSessionClips] = useState<GeneratedVideoClip[]>([]);
  const [isPlaying, setIsPlaying] = useState(true);

  const fileInputRef = useRef<HTMLInputElement>(null);
  const videoRef = useRef<HTMLVideoElement>(null);

  const handleFileUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const url = URL.createObjectURL(file);
    setPhotoUrl(url);
    onNotify('Foto de referencia cargada.');
  };

  const handleUseCamera = async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user' } });
      const video = document.createElement('video');
      video.srcObject = stream;
      await video.play();

      const canvas = document.createElement('canvas');
      canvas.width = video.videoWidth || 640;
      canvas.height = video.videoHeight || 480;
      const ctx = canvas.getContext('2d');
      ctx?.drawImage(video, 0, 0);

      stream.getTracks().forEach(t => t.stop());
      const capturedUrl = canvas.toDataURL('image/jpeg');
      setPhotoUrl(capturedUrl);
      onNotify('Foto capturada con la cámara del dispositivo.');
    } catch {
      onNotify('No se pudo acceder a la cámara web. Usa el selector de archivos.');
    }
  };

  const handleUseSample = () => {
    // Elegant SVG Studio gradient placeholder
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="960" height="540" viewBox="0 0 960 540">
      <defs>
        <linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stop-color="#0f172a"/>
          <stop offset="50%" stop-color="#1e293b"/>
          <stop offset="100%" stop-color="#0d9488"/>
        </linearGradient>
      </defs>
      <rect width="960" height="540" fill="url(#g)"/>
      <circle cx="480" cy="270" r="140" fill="#14b8a6" opacity="0.35"/>
      <circle cx="480" cy="270" r="90" fill="#818cf8" opacity="0.45"/>
      <text x="480" y="280" font-family="system-ui, sans-serif" font-weight="bold" font-size="28" fill="#ffffff" text-anchor="middle">SkillForge Studio Sample</text>
    </svg>`;
    const blob = new Blob([svg], { type: 'image/svg+xml' });
    const url = URL.createObjectURL(blob);
    setPhotoUrl(url);
    onNotify('Muestra de estudio cargada.');
  };

  const handleGenerate = async () => {
    if (!photoUrl) {
      onNotify('Primero carga o captura una fotografía de referencia.');
      return;
    }
    setGenerating(true);
    setProgress(0);
    setStatusMsg('Iniciando renderizado…');
    try {
      const clip = await generatePhotoToVideo({
        photoUrl,
        prompt,
        model,
        aspectRatio,
        durationSeconds: duration,
        resolution,
        onProgress: (pct, msg) => {
          setProgress(pct);
          setStatusMsg(msg);
        }
      });
      setGeneratedClip(clip);
      setSessionClips(prev => [clip, ...prev.slice(0, 5)]);
      onNotify('¡Video generado con éxito!');
    } catch {
      onNotify('Error al generar la animación.');
    } finally {
      setGenerating(false);
    }
  };

  const handleTogglePlay = () => {
    if (!videoRef.current) return;
    if (videoRef.current.paused) {
      videoRef.current.play();
      setIsPlaying(true);
    } else {
      videoRef.current.pause();
      setIsPlaying(false);
    }
  };

  const handleDownloadClip = async () => {
    if (!generatedClip) return;
    const filename = `SkillForge_${generatedClip.id}_${generatedClip.resolution}_${generatedClip.aspectRatio.replace(':', 'x')}.webm`;
    await downloadFileFromUrl(generatedClip.videoUrl, filename);
    onNotify(`Archivo ${filename} descargado.`);
  };

  const handleShareClip = async () => {
    if (!generatedClip) return;
    const res = await shareOrCopy({
      title: 'Animación con SkillForge AI',
      text: `🎬 Animación generada: "${generatedClip.prompt}" (${generatedClip.modelUsed})`,
      url: window.location.href
    });
    onNotify(res.message);
  };

  return (
    <div className="space-y-6">
      {/* Step 1: Reference Photo */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-5 sm:p-6 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-teal-500/15 text-teal-400 flex items-center justify-center">
              <Camera className="w-4 h-4" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">1. Fotografía de referencia</h2>
              <p className="text-xs text-slate-400">Sube una foto o captura una imagen con tu cámara web</p>
            </div>
          </div>
          {photoUrl && (
            <button
              onClick={() => setPhotoUrl(null)}
              className="text-xs text-slate-400 hover:text-red-400 transition"
            >
              Quitar foto
            </button>
          )}
        </div>

        <input
          type="file"
          ref={fileInputRef}
          onChange={handleFileUpload}
          accept="image/*"
          className="hidden"
        />

        {photoUrl ? (
          <div className="relative rounded-xl overflow-hidden border border-[#232d42] bg-black max-h-72 flex items-center justify-center group">
            <img src={photoUrl} alt="Referencia" className="max-h-72 object-contain" />
            <div className="absolute inset-0 bg-black/40 opacity-0 group-hover:opacity-100 transition flex items-center justify-center gap-3">
              <button
                onClick={() => fileInputRef.current?.click()}
                className="px-3.5 py-1.5 rounded-lg bg-white/20 hover:bg-white/30 text-white text-xs font-semibold backdrop-blur"
              >
                Cambiar foto
              </button>
            </div>
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <button
              onClick={() => fileInputRef.current?.click()}
              className="p-5 rounded-xl border border-dashed border-[#232d42] hover:border-teal-500/50 bg-[#0e1421] hover:bg-[#121a2c] flex flex-col items-center justify-center gap-2 transition text-slate-300 hover:text-white group"
            >
              <Upload className="w-6 h-6 text-teal-400 group-hover:scale-110 transition" />
              <span className="text-xs font-semibold">Subir archivo</span>
              <span className="text-[10px] text-slate-400">JPG, PNG o WebP</span>
            </button>

            <button
              onClick={handleUseCamera}
              className="p-5 rounded-xl border border-dashed border-[#232d42] hover:border-indigo-500/50 bg-[#0e1421] hover:bg-[#121a2c] flex flex-col items-center justify-center gap-2 transition text-slate-300 hover:text-white group"
            >
              <Camera className="w-6 h-6 text-indigo-400 group-hover:scale-110 transition" />
              <span className="text-xs font-semibold">Cámara Web</span>
              <span className="text-[10px] text-slate-400">Captura directa</span>
            </button>

            <button
              onClick={handleUseSample}
              className="p-5 rounded-xl border border-dashed border-[#232d42] hover:border-slate-500 bg-[#0e1421] hover:bg-[#121a2c] flex flex-col items-center justify-center gap-2 transition text-slate-300 hover:text-white group"
            >
              <Sparkles className="w-6 h-6 text-slate-400 group-hover:scale-110 transition" />
              <span className="text-xs font-semibold">Usar muestra</span>
              <span className="text-[10px] text-slate-400">Gradiente de estudio</span>
            </button>
          </div>
        )}
      </div>

      {/* Step 2: Animation Parameters */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-5 sm:p-6 space-y-4">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-lg bg-indigo-500/15 text-indigo-400 flex items-center justify-center">
            <Sliders className="w-4 h-4" />
          </div>
          <div>
            <h2 className="text-base font-bold text-white">2. Parámetros de animación</h2>
            <p className="text-xs text-slate-400">Selecciona modelo, relación de aspecto y dirección de movimiento</p>
          </div>
        </div>

        {/* Video model selection */}
        <div>
          <label className="block text-xs font-semibold text-slate-300 mb-2">Modelo de Video</label>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2.5">
            {VIDEO_MODELS.map(m => (
              <button
                key={m.id}
                onClick={() => setModel(m.id)}
                className={`p-3 rounded-xl border text-left transition flex flex-col justify-between ${
                  model === m.id
                    ? 'border-teal-500 bg-teal-500/10 text-white'
                    : 'border-[#232d42] bg-[#0e1421] text-slate-400 hover:text-slate-200'
                }`}
              >
                <div>
                  <div className="flex items-center justify-between mb-1">
                    <span className="text-xs font-bold text-white">{m.label}</span>
                    <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-[#1c2436] text-teal-300">
                      {m.badge}
                    </span>
                  </div>
                  <p className="text-[11px] text-slate-400 leading-snug">{m.description}</p>
                </div>
              </button>
            ))}
          </div>
        </div>

        {/* Aspect Ratio, Duration & Resolution */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div>
            <label className="block text-xs font-semibold text-slate-300 mb-1.5">Relación de Aspecto</label>
            <div className="grid grid-cols-2 gap-2">
              {(['16:9', '9:16'] as const).map(ratio => (
                <button
                  key={ratio}
                  onClick={() => setAspectRatio(ratio)}
                  className={`py-2 rounded-xl text-xs font-bold transition ${
                    aspectRatio === ratio
                      ? 'bg-teal-500 text-slate-950 shadow-sm'
                      : 'bg-[#0e1421] border border-[#232d42] text-slate-300 hover:bg-[#162033]'
                  }`}
                >
                  {ratio} {ratio === '16:9' ? '(Horizontal)' : '(Vertical)'}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-300 mb-1.5">Duración</label>
            <div className="grid grid-cols-3 gap-2">
              {[4, 6, 8].map(d => (
                <button
                  key={d}
                  onClick={() => setDuration(d)}
                  className={`py-2 rounded-xl text-xs font-bold transition ${
                    duration === d
                      ? 'bg-indigo-500 text-white shadow-sm'
                      : 'bg-[#0e1421] border border-[#232d42] text-slate-300 hover:bg-[#162033]'
                  }`}
                >
                  {d}s
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-300 mb-1.5">Resolución</label>
            <div className="grid grid-cols-2 gap-2">
              {(['720p', '1080p'] as const).map(res => (
                <button
                  key={res}
                  onClick={() => setResolution(res)}
                  className={`py-2 rounded-xl text-xs font-bold transition ${
                    resolution === res
                      ? 'bg-indigo-500 text-white shadow-sm'
                      : 'bg-[#0e1421] border border-[#232d42] text-slate-300 hover:bg-[#162033]'
                  }`}
                >
                  {res}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* Motion Prompt */}
        <div>
          <label className="block text-xs font-semibold text-slate-300 mb-1.5">
            Dirección de animación (Prompt)
          </label>
          <textarea
            value={prompt}
            onChange={e => setPrompt(e.target.value)}
            rows={2}
            className="w-full px-4 py-2.5 rounded-xl bg-[#0e1421] border border-[#232d42] text-sm text-white placeholder-slate-500 focus:outline-none focus:border-teal-500"
            placeholder="Describe el movimiento de cámara, luz y atmósfera…"
          />
        </div>

        {/* Preset chips */}
        <div className="space-y-1.5">
          <span className="text-[11px] font-semibold text-slate-400">Estilos y movimientos sugeridos:</span>
          <div className="flex flex-wrap gap-2">
            {MOTION_PRESETS.map((p, idx) => (
              <button
                key={idx}
                onClick={() => setPrompt(p)}
                className="px-2.5 py-1 rounded-lg bg-[#0e1421] hover:bg-[#162033] border border-[#232d42] text-[11px] text-slate-300 text-left transition"
              >
                {p}
              </button>
            ))}
          </div>
        </div>

        {/* Generate Button */}
        <button
          onClick={handleGenerate}
          disabled={generating || !photoUrl}
          className="w-full py-3.5 rounded-xl bg-gradient-to-r from-teal-500 to-indigo-600 hover:from-teal-400 hover:to-indigo-500 disabled:opacity-50 text-white font-bold text-sm transition shadow-lg shadow-teal-500/20 flex items-center justify-center gap-2"
        >
          {generating ? (
            <span className="inline-block w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
          ) : (
            <Film className="w-4 h-4" />
          )}
          <span>{generating ? 'Generando animación IA…' : 'Animar foto a video'}</span>
        </button>
      </div>

      {/* Progress Card */}
      {generating && (
        <div className="rounded-2xl border border-teal-500/40 bg-[#131926] p-5 space-y-3">
          <div className="flex items-center justify-between text-xs font-bold text-white">
            <span className="flex items-center gap-2">
              <Sparkles className="w-4 h-4 text-teal-400 animate-pulse" />
              <span>{statusMsg}</span>
            </span>
            <span className="font-mono text-teal-400">{progress}%</span>
          </div>
          <div className="w-full h-2 rounded-full bg-[#0e1421] overflow-hidden">
            <div
              className="h-full bg-gradient-to-r from-teal-500 to-indigo-500 transition-all duration-300"
              style={{ width: `${progress}%` }}
            />
          </div>
        </div>
      )}

      {/* Video Player Output */}
      {generatedClip && (
        <div className="rounded-2xl border border-teal-500/40 bg-[#131926] p-5 sm:p-6 space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Film className="w-4 h-4 text-teal-400" />
              <h3 className="text-base font-bold text-white">Video generado</h3>
            </div>
            <span className="px-2 py-0.5 rounded bg-teal-500/10 text-teal-300 border border-teal-500/20 text-xs font-mono">
              {generatedClip.modelUsed} • {generatedClip.aspectRatio} • {generatedClip.durationSeconds}s
            </span>
          </div>

          {/* HTML5 Video */}
          <div className="relative rounded-xl overflow-hidden bg-black flex items-center justify-center border border-[#232d42]">
            <video
              ref={videoRef}
              src={generatedClip.videoUrl}
              autoPlay
              loop
              playsInline
              className={`max-h-96 ${generatedClip.aspectRatio === '9:16' ? 'w-auto' : 'w-full'}`}
              onPlay={() => setIsPlaying(true)}
              onPause={() => setIsPlaying(false)}
            />

            {/* Overlaid player controls */}
            <div className="absolute bottom-3 left-1/2 -translate-x-1/2 flex items-center gap-2 px-3 py-1.5 rounded-full bg-black/60 backdrop-blur border border-white/10">
              <button
                onClick={handleTogglePlay}
                className="p-1.5 text-white hover:text-teal-400 transition"
              >
                {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
              </button>
              <button
                onClick={() => {
                  if (videoRef.current) {
                    videoRef.current.currentTime = 0;
                    videoRef.current.play();
                  }
                }}
                className="p-1.5 text-white hover:text-teal-400 transition"
              >
                <RotateCcw className="w-4 h-4" />
              </button>
            </div>
          </div>

          <p className="text-xs text-slate-300 italic">
            Prompt: "{generatedClip.prompt}"
          </p>

          {/* Action buttons */}
          <div className="flex flex-wrap items-center gap-3 pt-1">
            <button
              onClick={handleDownloadClip}
              className="flex-1 py-2.5 rounded-xl bg-teal-600 hover:bg-teal-500 text-white font-bold text-xs transition flex items-center justify-center gap-2 shadow-sm"
            >
              <Download className="w-4 h-4" />
              <span>Descargar video</span>
            </button>
            <button
              onClick={handleShareClip}
              className="flex-1 py-2.5 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white font-bold text-xs transition flex items-center justify-center gap-2 shadow-sm"
            >
              <Share2 className="w-4 h-4" />
              <span>Compartir con otras apps</span>
            </button>
          </div>
        </div>
      )}

      {/* Session clips strip */}
      {sessionClips.length > 0 && (
        <div className="space-y-3">
          <h3 className="text-xs font-bold text-slate-400 uppercase tracking-wider">Historial de la sesión</h3>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {sessionClips.map(clip => (
              <div
                key={clip.id}
                onClick={() => setGeneratedClip(clip)}
                className="p-2.5 rounded-xl border border-[#232d42] bg-[#0e1421] hover:bg-[#131926] transition cursor-pointer space-y-1.5"
              >
                <div className="relative rounded-lg overflow-hidden bg-black h-20 flex items-center justify-center">
                  <img src={clip.sourcePhotoUrl} alt="Clip" className="w-full h-full object-cover" />
                  <div className="absolute inset-0 bg-black/30 flex items-center justify-center">
                    <Play className="w-5 h-5 text-white opacity-80" />
                  </div>
                </div>
                <div className="text-[11px] font-bold text-white truncate">{clip.prompt}</div>
                <div className="text-[10px] text-teal-400 font-mono">{clip.aspectRatio} • {clip.durationSeconds}s</div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
