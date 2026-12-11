import React, { useState } from 'react';
import {
  MapPin,
  Sparkles,
  Download,
  Share2,
  Copy,
  CheckCircle2,
  BookOpen,
  Calendar
} from 'lucide-react';
import { GeneratedRoadmap } from '../types';
import { generateRoadmap } from '../services/roadmapService';
import { exportTextAsFile } from '../services/downloadService';
import { shareOrCopy } from '../services/shareService';

interface RoadmapTabProps {
  onNotify: (msg: string) => void;
}

export const RoadmapTab: React.FC<RoadmapTabProps> = ({ onNotify }) => {
  const [topic, setTopic] = useState('Jetpack Compose y Kotlin Multiplatform');
  const [level, setLevel] = useState<'Principiante' | 'Intermedio' | 'Avanzado'>('Intermedio');
  const [loading, setLoading] = useState(false);
  const [roadmap, setRoadmap] = useState<GeneratedRoadmap | null>(null);

  const quickTopics = [
    'Jetpack Compose y Wasm',
    'Gemini API y Search Grounding',
    'Veo 3 y Video Generativo',
    'Arquitectura Limpia en Android',
    'TypeScript y React Moderno'
  ];

  const handleGenerate = async (customTopic?: string) => {
    const t = customTopic || topic;
    if (!t.trim()) return;
    setLoading(true);
    try {
      const plan = await generateRoadmap(t, level);
      setRoadmap(plan);
      onNotify('Ruta educativa generada con éxito.');
    } catch {
      onNotify('Error al generar la ruta.');
    } finally {
      setLoading(false);
    }
  };

  const handleExportMarkdown = () => {
    if (!roadmap) return;
    const filename = `Ruta_${roadmap.topic.replace(/[^a-zA-Z0-9]/g, '_')}_${roadmap.level}.md`;
    exportTextAsFile(roadmap.markdown, filename);
    onNotify(`Archivo ${filename} descargado.`);
  };

  const handleShareRoadmap = async () => {
    if (!roadmap) return;
    const res = await shareOrCopy({
      title: `Ruta de aprendizaje: ${roadmap.topic} (${roadmap.level})`,
      text: `${roadmap.summary}\n\n${roadmap.markdown.slice(0, 400)}…`
    });
    onNotify(res.message);
  };

  const handleCopyMarkdown = async () => {
    if (!roadmap) return;
    try {
      await navigator.clipboard.writeText(roadmap.markdown);
      onNotify('Plan en formato Markdown copiado al portapapeles.');
    } catch {
      onNotify('Error al copiar el plan.');
    }
  };

  return (
    <div className="space-y-6">
      {/* Header card */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-6 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-teal-500/15 text-teal-400 flex items-center justify-center">
              <MapPin className="w-4 h-4" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Explorador de Rutas Educativas</h2>
              <p className="text-xs text-slate-400">Diseña planes de estudio estructurados paso a paso con IA</p>
            </div>
          </div>
          <span className="px-2 py-0.5 rounded bg-indigo-500/10 text-indigo-300 border border-indigo-500/20 text-[11px] font-mono font-bold">
            GEMINI ROADMAP
          </span>
        </div>

        {/* Inputs */}
        <div className="space-y-3">
          <div>
            <label className="block text-xs font-semibold text-slate-300 mb-1.5">
              Tema o tecnología a aprender
            </label>
            <div className="flex flex-col sm:flex-row gap-2">
              <input
                type="text"
                value={topic}
                onChange={e => setTopic(e.target.value)}
                onKeyDown={e => e.key === 'Enter' && handleGenerate()}
                placeholder="Ej. Jetpack Compose, Kotlin Wasm, Ciencia de Datos…"
                className="flex-1 px-4 py-2.5 rounded-xl bg-[#0e1421] border border-[#232d42] text-sm text-white placeholder-slate-500 focus:outline-none focus:border-teal-500 transition"
              />
              <button
                onClick={() => handleGenerate()}
                disabled={loading || !topic.trim()}
                className="px-6 py-2.5 rounded-xl bg-teal-600 hover:bg-teal-500 disabled:opacity-50 text-white font-semibold text-sm transition flex items-center justify-center gap-2 shadow-sm shadow-teal-600/30 shrink-0"
              >
                {loading ? (
                  <span className="inline-block w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                ) : (
                  <Sparkles className="w-4 h-4" />
                )}
                <span>Generar ruta</span>
              </button>
            </div>
          </div>

          {/* Level selector */}
          <div className="flex items-center gap-2">
            <span className="text-xs text-slate-400 font-medium">Nivel:</span>
            {(['Principiante', 'Intermedio', 'Avanzado'] as const).map(lvl => (
              <button
                key={lvl}
                onClick={() => setLevel(lvl)}
                className={`px-3 py-1 rounded-lg text-xs font-semibold transition ${
                  level === lvl
                    ? 'bg-teal-500 text-slate-950 font-bold'
                    : 'bg-[#1c2436] text-slate-300 hover:bg-[#253046] border border-[#232d42]'
                }`}
              >
                {lvl}
              </button>
            ))}
          </div>

          {/* Quick suggestions */}
          <div className="flex flex-wrap items-center gap-2 pt-1">
            <span className="text-xs text-slate-400">Sugerencias:</span>
            {quickTopics.map((t, idx) => (
              <button
                key={idx}
                onClick={() => {
                  setTopic(t);
                  handleGenerate(t);
                }}
                className="px-2.5 py-1 rounded-lg bg-[#1a2233] hover:bg-[#222d44] border border-[#232d42] text-[11px] text-slate-300 transition"
              >
                {t}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Generated Roadmap Display */}
      {roadmap && (
        <div className="space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 p-4 rounded-xl bg-[#131926] border border-teal-500/30">
            <div>
              <div className="flex items-center gap-2">
                <h3 className="text-base font-bold text-white">{roadmap.topic}</h3>
                <span className="px-2 py-0.5 rounded text-[11px] font-semibold bg-teal-500/10 text-teal-300 border border-teal-500/20">
                  {roadmap.level}
                </span>
              </div>
              <p className="text-xs text-slate-400 mt-1">{roadmap.summary}</p>
            </div>

            <div className="flex items-center gap-2">
              <button
                onClick={handleShareRoadmap}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-teal-500/15 hover:bg-teal-500/25 text-teal-300 border border-teal-500/30 text-xs font-semibold transition"
              >
                <Share2 className="w-3.5 h-3.5" />
                <span>Compartir</span>
              </button>
              <button
                onClick={handleExportMarkdown}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-teal-600 hover:bg-teal-500 text-white text-xs font-semibold transition shadow-sm"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Descargar .md</span>
              </button>
              <button
                onClick={handleCopyMarkdown}
                className="p-1.5 rounded-lg bg-[#1c2436] hover:bg-[#253046] border border-[#232d42] text-slate-300 transition"
                title="Copiar texto markdown"
              >
                <Copy className="w-4 h-4" />
              </button>
            </div>
          </div>

          {/* Module timeline */}
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {roadmap.modules.map((m, idx) => (
              <div
                key={idx}
                className="p-5 rounded-2xl border border-[#232d42] bg-[#0e1421] space-y-3"
              >
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <div className="w-6 h-6 rounded-full bg-teal-500/20 text-teal-400 text-xs font-bold flex items-center justify-center">
                      {idx + 1}
                    </div>
                    <span className="text-xs font-bold text-white">{m.title}</span>
                  </div>
                  <div className="flex items-center gap-1 text-[11px] text-slate-400 font-mono">
                    <Calendar className="w-3 h-3 text-teal-400" />
                    <span>{m.duration}</span>
                  </div>
                </div>

                <div className="space-y-1.5">
                  <span className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider">Temas clave</span>
                  {m.topics.map((t, i) => (
                    <div key={i} className="flex items-start gap-2 text-xs text-slate-300">
                      <CheckCircle2 className="w-3.5 h-3.5 text-teal-500 shrink-0 mt-0.5" />
                      <span>{t}</span>
                    </div>
                  ))}
                </div>

                <div className="space-y-1 pt-2 border-t border-[#232d42]/70">
                  <span className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider">Recursos</span>
                  {m.resources.map((r, i) => (
                    <div key={i} className="flex items-center gap-1.5 text-[11px] text-indigo-400">
                      <BookOpen className="w-3 h-3 shrink-0" />
                      <span className="truncate">{r}</span>
                    </div>
                  ))}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
