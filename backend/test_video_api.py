import base64
import os
import unittest
from unittest.mock import patch

from backend.video_api import GenerateRequest, _configured_providers, _image_data_uri


class VideoGatewayTests(unittest.TestCase):
    def test_auto_provider_order_uses_only_configured_keys(self):
        with patch.dict(os.environ, {
            "SKILLFORGE_VIDEO_PROVIDER_ORDER": "luma,kling,runway",
            "LUMA_API_KEY": "",
            "KLING_API_KEY": "test-kling",
            "RUNWAY_API_KEY": "test-runway",
        }, clear=False):
            self.assertEqual(_configured_providers(), ["kling", "runway"])

    def test_image_base64_is_converted_to_data_uri(self):
        raw = base64.b64encode(b"fake-image-bytes").decode("ascii")
        request = GenerateRequest(prompt="Animate this image", image_base64=raw)
        self.assertEqual(_image_data_uri(request), f"data:image/jpeg;base64,{raw}")

    def test_existing_data_uri_is_preserved(self):
        raw = base64.b64encode(b"fake-image-bytes").decode("ascii")
        uri = f"data:image/png;base64,{raw}"
        request = GenerateRequest(prompt="Animate this image", image_base64=uri, mime_type="image/png")
        self.assertEqual(_image_data_uri(request), uri)

    def test_duration_and_ratio_validation(self):
        with self.assertRaises(Exception):
            GenerateRequest(prompt="ok", image_base64="x" * 32, duration_seconds=99)
        with self.assertRaises(Exception):
            GenerateRequest(prompt="ok", image_base64="x" * 32, aspect_ratio="4:3")


if __name__ == "__main__":
    unittest.main()
