"""One-shot smoke test for the Gemini Interactions API."""
import os
from dotenv import load_dotenv
from google import genai

load_dotenv()

api_key = os.getenv("GEMINI_API_KEY")
if not api_key:
    raise SystemExit(
        "GEMINI_API_KEY is missing. Copy backend/.env.example to backend/.env "
        "and add your key from https://aistudio.google.com/apikey."
    )

model = os.getenv("GEMINI_MODEL", "gemini-4-hydrogen")
client = genai.Client(api_key=api_key)

interaction = client.interactions.create(
    model=model,
    input="Reply in Spanish with one short sentence confirming that SkillForge can reach Gemini through the Interactions API.",
)

print(f"Model: {model}")
print(f"Interaction ID: {interaction.id}")
print(f"Status: {interaction.status}")
print("Gemini reply:")
print(interaction.output_text or "(No text output returned)")
