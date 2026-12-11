import React, { useState } from 'react';
import {
  Search,
  Copy,
  Check,
  Share2,
  ExternalLink,
  Terminal,
  Sparkles,
  Layers,
  Filter
} from 'lucide-react';
import { SKILL_CATALOG, QUICK_SEARCH_QUERIES } from '../data/catalog';
import { GeminiSkillInfo, GroundedResult } from '../types';
import { runGroundedSearch } from '../services/geminiService';
import { shareOrCopy } from '../services/shareService';

interface SkillsExplorerTabProps {
  onNotify: (msg: string) => void;
  onAnimateSkill?: (skill: GeminiSkillInfo) => void;
}

export const SkillsExplorerTab: React.FC<SkillsExplorerTabProps> = ({ onNotify, onAnimateSkill }) => {
  const [selectedSkill, setSelectedSkill] = useState<GeminiSkillInfo>(SKILL_CATALOG[0]);
  const [filterQuery, setFilterQuery] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [searchLoading, setSearchLoading] = useState(false);
  const [searchResult, setSearchResult] = useState<GroundedResult | null>(null);
  const [copiedCmd, setCopiedCmd] = useState<string | null>(null);

  const filteredSkills = SKILL_CATALOG.filter(s =>
    s.title.toLowerCase().includes(filterQuery.toLowerCase()) ||
    s.summary.toLowerCase().includes(filterQuery.toLowerCase()) ||
    s.badge.toLowerCase().includes(filterQuery.toLowerCase())
  );

  const handleCopy = async (text: string, label = 'Comando') => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedCmd(text);
      onNotify(`${label} copiado al portapapeles.`);
      setTimeout(() => setCopiedCmd(null), 2000);
    } catch {
      onNotify('Error al copiar.');
    }
  };

  const handleRunSearch = async (queryText?: string) => {
    const q = (queryText !== undefined ? queryText : searchQuery).trim();
    if (!q) return;
    setSearchQuery(q);
    setSearchLoading(true);
    setSearchResult(null);
    try {
      const result = await runGroundedSearch(q);
      setSearchResult(result);
    } catch {
      onNotify('No se pudo completar la búsqueda fundamentada.');
    } finally {
      setSearchLoading(false);
    }
  };

  const handleShareSearch = async () => {
    if (!searchResult) return;
    const body = `${searchResult.text}\n\nFuentes:\n${searchResult.sources.map(s => `- ${s.title}: ${s.uri}`).join('\n')}`;
    const res = await shareOrCopy({
      title: `Búsqueda SkillForge: ${searchQuery}`,
      text: body
    });
    onNotify(res.message);
  };

  return (
    <div className="space-y-6">
      {/* Hero Banner */}
      <div className="relative overflow-hidden rounded-2xl border border-[#232d42] bg-gradient-to-br from-[#121826] via-[#0d1424] to-[#0a0f1d] p-6 sm:p-8">
        <div className="relative z-10 max-w-2xl space-y-3">
          <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-teal-500/10 border border-teal-500/25 text-teal-400 text-xs font-semibold">
            <Sparkles className="w-3.5 h-3.5" />
            <span>GOOGLE-GEMINI / GEMINI-SKILLS</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white">
            Centro de Habilidades Gemini & Búsqueda en Vivo
          </h1>
          <p className="text-sm text-slate-300 leading-relaxed">
            Explora la suite oficial de habilidades para agentes, automatiza tareas con comandos CLI y consulta documentación actualizada con Búsqueda de Google y modelos Gemini.
          </p>
        </div>
      </div>

      {/* CLI Command Builder */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-5 sm:p-6 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-teal-500/15 text-teal-400 flex items-center justify-center">
              <Terminal className="w-4 h-4" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Comando rápido de instalación</h2>
              <p className="text-xs text-slate-400">Selecciona una habilidad para ver su comando npx</p>
            </div>
          </div>
          <span className="px-2.5 py-1 rounded-lg bg-indigo-500/10 text-indigo-300 border border-indigo-500/20 text-xs font-mono font-semibold">
            {selectedSkill.badge}
          </span>
        </div>

        {/* Quick select pills */}
        <div className="flex flex-wrap gap-2">
          {SKILL_CATALOG.map(s => (
            <button
              key={s.id}
              onClick={() => setSelectedSkill(s)}
              className={`px-3 py-1.5 rounded-xl text-xs font-medium transition ${
                selectedSkill.id === s.id
                  ? 'bg-teal-500 text-slate-950 font-bold shadow-md shadow-teal-500/20'
                  : 'bg-[#1c2436] text-slate-300 hover:bg-[#253046] border border-[#232d42]'
              }`}
            >
              {s.title}
            </button>
          ))}
        </div>

        {/* Command code block */}
        <div className="flex items-center justify-between gap-3 p-3.5 rounded-xl bg-[#090d16] border border-[#232d42] font-mono text-xs text-teal-300">
          <div className="truncate select-all">{selectedSkill.installCommand}</div>
          <button
            onClick={() => handleCopy(selectedSkill.installCommand, 'Comando de instalación')}
            className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-teal-500/15 hover:bg-teal-500/25 text-teal-300 border border-teal-500/30 transition text-xs font-sans font-semibold shrink-0"
          >
            {copiedCmd === selectedSkill.installCommand ? <Check className="w-3.5 h-3.5 text-teal-400" /> : <Copy className="w-3.5 h-3.5" />}
            <span>Copiar</span>
          </button>
        </div>

        {/* Action row */}
        <div className="flex flex-wrap items-center gap-3 pt-1">
          <button
            onClick={() => handleRunSearch(`Explica a fondo ${selectedSkill.title} y sus casos de uso`)}
            className="flex items-center gap-2 px-4 py-2 rounded-xl bg-teal-600 hover:bg-teal-500 text-white text-xs font-semibold transition"
          >
            <Search className="w-3.5 h-3.5" />
            <span>Consultar docs de {selectedSkill.title}</span>
          </button>
          {onAnimateSkill && (
            <button
              onClick={() => onAnimateSkill(selectedSkill)}
              className="flex items-center gap-2 px-4 py-2 rounded-xl bg-[#1c2436] hover:bg-[#253046] border border-[#232d42] text-slate-200 text-xs font-semibold transition"
            >
              <Sparkles className="w-3.5 h-3.5 text-indigo-400" />
              <span>Animar demostración en video</span>
            </button>
          )}
        </div>
      </div>

      {/* Google Search Grounding Section */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-5 sm:p-6 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-indigo-500/15 text-indigo-400 flex items-center justify-center">
              <Search className="w-4 h-4" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Búsqueda con Google Search Grounding</h2>
              <p className="text-xs text-slate-400">gemini-4-hydrogen • Datos web verificados en tiempo real</p>
            </div>
          </div>
          <span className="px-2 py-0.5 rounded bg-teal-500/10 text-teal-400 border border-teal-500/20 text-[11px] font-mono font-bold">
            LIVE GROUNDING
          </span>
        </div>

        {/* Input box */}
        <div className="flex flex-col sm:flex-row gap-2">
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={searchQuery}
              onChange={e => setSearchQuery(e.target.value)}
              onKeyDown={e => e.key === 'Enter' && handleRunSearch()}
              placeholder="Pregunta sobre gemini-api-cli, parámetros o novedades de Gemini…"
              className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-[#0e1421] border border-[#232d42] text-sm text-white placeholder-slate-500 focus:outline-none focus:border-teal-500 transition"
            />
          </div>
          <button
            onClick={() => handleRunSearch()}
            disabled={searchLoading || !searchQuery.trim()}
            className="px-5 py-2.5 rounded-xl bg-teal-600 hover:bg-teal-500 disabled:opacity-50 text-white font-semibold text-sm transition shrink-0 flex items-center justify-center gap-2 shadow-sm shadow-teal-600/30"
          >
            {searchLoading ? (
              <span className="inline-block w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            ) : (
              <Search className="w-4 h-4" />
            )}
            <span>Buscar ahora</span>
          </button>
        </div>

        {/* Suggestion chips */}
        <div className="flex flex-wrap gap-2">
          {QUICK_SEARCH_QUERIES.map((q, idx) => (
            <button
              key={idx}
              onClick={() => handleRunSearch(q)}
              className="px-3 py-1.5 rounded-xl bg-[#1a2233] hover:bg-[#222d44] border border-[#232d42] text-xs text-slate-300 transition text-left"
            >
              {q}
            </button>
          ))}
        </div>

        {/* Results Card */}
        {searchResult && (
          <div className="rounded-xl border border-teal-500/30 bg-[#0c121e] p-4 sm:p-5 space-y-4">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold text-teal-400 flex items-center gap-1.5">
                <Sparkles className="w-3.5 h-3.5" />
                Respuesta fundamentada • {searchResult.modelUsed}
              </span>
              <div className="flex items-center gap-2">
                <button
                  onClick={handleShareSearch}
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-teal-500/15 hover:bg-teal-500/25 text-teal-300 border border-teal-500/30 text-xs font-semibold transition"
                >
                  <Share2 className="w-3.5 h-3.5" />
                  <span>Compartir</span>
                </button>
                <button
                  onClick={() => handleCopy(searchResult.text, 'Respuesta')}
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#1c2436] hover:bg-[#253046] text-slate-300 border border-[#232d42] text-xs font-semibold transition"
                >
                  <Copy className="w-3.5 h-3.5" />
                  <span>Copiar</span>
                </button>
              </div>
            </div>

            <div className="text-sm text-slate-200 leading-relaxed whitespace-pre-wrap font-sans">
              {searchResult.text}
            </div>

            {/* Grounding sources */}
            {searchResult.sources.length > 0 && (
              <div className="space-y-2 pt-2 border-t border-[#232d42]">
                <h4 className="text-xs font-semibold text-slate-400 uppercase tracking-wider">Fuentes verificadas en Google</h4>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  {searchResult.sources.map((s, idx) => (
                    <a
                      key={idx}
                      href={s.uri}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="flex items-center justify-between p-2.5 rounded-lg bg-[#141b29] hover:bg-[#1a2336] border border-[#232d42] text-xs text-slate-300 transition group"
                    >
                      <span className="truncate pr-2 font-medium group-hover:text-teal-300">{s.title}</span>
                      <ExternalLink className="w-3.5 h-3.5 text-slate-500 group-hover:text-teal-400 shrink-0" />
                    </a>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Skills Catalog */}
      <div className="space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <Layers className="w-5 h-5 text-teal-400" />
            <h2 className="text-lg font-bold text-white">Catálogo de Habilidades Gemini</h2>
          </div>
          <div className="relative w-full sm:w-64">
            <Filter className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={filterQuery}
              onChange={e => setFilterQuery(e.target.value)}
              placeholder="Filtrar habilidades…"
              className="w-full pl-9 pr-3 py-1.5 rounded-xl bg-[#131926] border border-[#232d42] text-xs text-white placeholder-slate-500 focus:outline-none focus:border-teal-500"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {filteredSkills.map(skill => (
            <div
              key={skill.id}
              onClick={() => setSelectedSkill(skill)}
              className={`p-5 rounded-2xl border transition cursor-pointer flex flex-col justify-between ${
                selectedSkill.id === skill.id
                  ? 'border-teal-500/50 bg-[#131926] shadow-lg shadow-teal-500/5'
                  : 'border-[#232d42] bg-[#0e1421] hover:bg-[#131926]'
              }`}
            >
              <div className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold text-teal-400">{skill.title}</span>
                  <span className="px-2 py-0.5 rounded text-[11px] font-semibold bg-[#1c2436] text-slate-300 border border-[#232d42]">
                    {skill.badge}
                  </span>
                </div>
                <p className="text-xs text-slate-300 leading-relaxed">{skill.summary}</p>
                <div className="space-y-1 pt-1">
                  {skill.highlights.map((h, i) => (
                    <div key={i} className="flex items-center gap-2 text-[11px] text-slate-400">
                      <span className="w-1.5 h-1.5 rounded-full bg-teal-500" />
                      <span>{h}</span>
                    </div>
                  ))}
                </div>
              </div>

              <div className="pt-4 mt-3 border-t border-[#232d42]/60 flex items-center justify-between gap-2">
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    handleCopy(skill.sampleCliCommand, 'Ejemplo CLI');
                  }}
                  className="flex items-center gap-1.5 text-xs text-teal-400 hover:text-teal-300 font-semibold"
                >
                  <Copy className="w-3.5 h-3.5" />
                  <span>Copiar ejemplo CLI</span>
                </button>
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    setSelectedSkill(skill);
                    handleRunSearch(`Documentación y opciones de ${skill.title}`);
                  }}
                  className="text-xs text-slate-400 hover:text-white"
                >
                  Ver docs →
                </button>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
