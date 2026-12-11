import React, { useState } from 'react';
import {
  Download,
  FolderOpen,
  Globe,
  Share2,
  FileVideo
} from 'lucide-react';
import { DownloadItem } from '../types';
import { downloadFileFromUrl } from '../services/downloadService';
import { shareOrCopy } from '../services/shareService';

interface DownloadsTabProps {
  onNotify: (msg: string) => void;
}

export const DownloadsTab: React.FC<DownloadsTabProps> = ({ onNotify }) => {
  const [urlDraft, setUrlDraft] = useState('');
  const [downloading, setDownloading] = useState(false);
  const [downloadList, setDownloadList] = useState<DownloadItem[]>([
    {
      id: 'dl_init_1',
      name: 'guia_gemini_skills.pdf',
      sizeBytes: 1048576,
      mimeType: 'application/pdf',
      url: 'https://ai.google.dev',
      timestamp: Date.now() - 3600000
    }
  ]);

  const handleDownloadUrl = async () => {
    const u = urlDraft.trim();
    if (!u) return;
    setDownloading(true);
    try {
      const res = await downloadFileFromUrl(u);
      const item: DownloadItem = {
        id: `dl_${Date.now()}`,
        name: res.filename,
        sizeBytes: res.sizeBytes,
        mimeType: 'application/octet-stream',
        url: u,
        sourceUrl: u,
        timestamp: Date.now()
      };
      setDownloadList(prev => [item, ...prev]);
      onNotify(`Descargando "${res.filename}" directamente en tu navegador.`);
      setUrlDraft('');
    } catch {
      onNotify('No se pudo descargar el archivo de la URL ingresada.');
    } finally {
      setDownloading(false);
    }
  };

  const handleShareItem = async (item: DownloadItem) => {
    const res = await shareOrCopy({
      title: item.name,
      text: `Archivo descargado con SkillForge: ${item.name}`,
      url: item.url
    });
    onNotify(res.message);
  };

  return (
    <div className="space-y-6">
      {/* URL Downloader Card */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-5 sm:p-6 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-teal-500/15 text-teal-400 flex items-center justify-center">
              <Download className="w-4 h-4" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Descargador de archivos web</h2>
              <p className="text-xs text-slate-400">Descarga videos, PDFs o APKs directamente a la carpeta de Descargas</p>
            </div>
          </div>
          <span className="px-2 py-0.5 rounded bg-teal-500/10 text-teal-400 border border-teal-500/20 text-[11px] font-mono font-bold">
            BROWSER DOWNLOADS
          </span>
        </div>

        <div className="flex flex-col sm:flex-row gap-2">
          <div className="relative flex-1">
            <Globe className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={urlDraft}
              onChange={e => setUrlDraft(e.target.value)}
              onKeyDown={e => e.key === 'Enter' && handleDownloadUrl()}
              placeholder="https://ejemplo.com/archivo.mp4 o URL web…"
              className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-[#0e1421] border border-[#232d42] text-sm text-white placeholder-slate-500 focus:outline-none focus:border-teal-500 transition"
            />
          </div>
          <button
            onClick={handleDownloadUrl}
            disabled={downloading || !urlDraft.trim()}
            className="px-6 py-2.5 rounded-xl bg-teal-600 hover:bg-teal-500 disabled:opacity-50 text-white font-semibold text-sm transition shrink-0 flex items-center justify-center gap-2 shadow-sm"
          >
            {downloading ? (
              <span className="inline-block w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            ) : (
              <Download className="w-4 h-4" />
            )}
            <span>Descargar archivo</span>
          </button>
        </div>

        <div className="p-3 rounded-xl bg-[#0e1421] border border-[#232d42] flex items-center gap-2.5 text-xs text-slate-400">
          <FolderOpen className="w-4 h-4 text-teal-400 shrink-0" />
          <span>
            En la web, los archivos se descargan automáticamente en la carpeta <strong className="text-slate-200">Descargas</strong> de tu ordenador o teléfono.
          </span>
        </div>
      </div>

      {/* Download History List */}
      <div className="space-y-3">
        <h3 className="text-xs font-bold text-slate-400 uppercase tracking-wider">Historial de descargas</h3>
        <div className="space-y-2">
          {downloadList.map(item => (
            <div
              key={item.id}
              className="p-4 rounded-xl border border-[#232d42] bg-[#0e1421] hover:bg-[#131926] transition flex items-center justify-between gap-3"
            >
              <div className="flex items-center gap-3 truncate">
                <div className="w-9 h-9 rounded-lg bg-[#1c2436] flex items-center justify-center text-teal-400 shrink-0">
                  <FileVideo className="w-4 h-4" />
                </div>
                <div className="truncate">
                  <div className="text-xs font-bold text-white truncate">{item.name}</div>
                  <div className="text-[10px] text-slate-400">
                    {(item.sizeBytes / 1024 / 1024).toFixed(2)} MB • {new Date(item.timestamp).toLocaleTimeString()}
                  </div>
                </div>
              </div>

              <div className="flex items-center gap-2 shrink-0">
                <button
                  onClick={() => handleShareItem(item)}
                  className="p-2 rounded-lg bg-[#1c2436] hover:bg-[#253046] text-slate-300 transition"
                  title="Compartir enlace o archivo"
                >
                  <Share2 className="w-3.5 h-3.5" />
                </button>
                <a
                  href={item.url}
                  download={item.name}
                  className="px-3 py-1.5 rounded-lg bg-teal-500/15 hover:bg-teal-500/25 text-teal-300 border border-teal-500/30 text-xs font-semibold flex items-center gap-1.5 transition"
                >
                  <Download className="w-3.5 h-3.5" />
                  <span>Descargar</span>
                </a>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
