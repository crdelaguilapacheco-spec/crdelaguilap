import React, { useState } from 'react';
import {
  Key,
  Globe,
  Server,
  Save,
  Check
} from 'lucide-react';
import { getStoredApiKey, setStoredApiKey } from '../services/geminiService';

interface SettingsTabProps {
  onNotify: (msg: string) => void;
}

export const SettingsTab: React.FC<SettingsTabProps> = ({ onNotify }) => {
  const [apiKey, setApiKey] = useState(getStoredApiKey());
  const [saved, setSaved] = useState(false);

  const handleSaveKey = () => {
    setStoredApiKey(apiKey);
    setSaved(true);
    onNotify('Clave de API de Gemini guardada en tu navegador.');
    setTimeout(() => setSaved(false), 2000);
  };

  return (
    <div className="space-y-6">
      {/* API Key configuration */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-5 sm:p-6 space-y-4">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-lg bg-teal-500/15 text-teal-400 flex items-center justify-center">
            <Key className="w-4 h-4" />
          </div>
          <div>
            <h2 className="text-base font-bold text-white">Configuración de Gemini API</h2>
            <p className="text-xs text-slate-400">Guarda tu clave de Google AI Studio para llamadas en vivo con Search Grounding</p>
          </div>
        </div>

        <div className="space-y-2">
          <label className="block text-xs font-semibold text-slate-300">
            GEMINI_API_KEY
          </label>
          <div className="flex flex-col sm:flex-row gap-2">
            <input
              type="password"
              value={apiKey}
              onChange={e => setApiKey(e.target.value)}
              placeholder="AIzaSy…"
              className="flex-1 px-4 py-2.5 rounded-xl bg-[#0e1421] border border-[#232d42] text-sm text-white placeholder-slate-500 focus:outline-none focus:border-teal-500 font-mono transition"
            />
            <button
              onClick={handleSaveKey}
              className="px-5 py-2.5 rounded-xl bg-teal-600 hover:bg-teal-500 text-white font-semibold text-sm transition flex items-center justify-center gap-2 shrink-0 shadow-sm"
            >
              {saved ? <Check className="w-4 h-4" /> : <Save className="w-4 h-4" />}
              <span>{saved ? 'Guardado' : 'Guardar clave'}</span>
            </button>
          </div>
          <p className="text-[11px] text-slate-400">
            La clave se almacena de forma segura en el almacenamiento local (<code className="text-teal-400">localStorage</code>) de tu navegador y nunca se comparte externamente.
          </p>
        </div>
      </div>

      {/* Migration Comparison Matrix */}
      <div className="rounded-2xl border border-[#232d42] bg-[#131926] p-5 sm:p-6 space-y-4">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-lg bg-indigo-500/15 text-indigo-400 flex items-center justify-center">
            <Globe className="w-4 h-4" />
          </div>
          <div>
            <h2 className="text-base font-bold text-white">Arquitectura: Android vs Versión Web</h2>
            <p className="text-xs text-slate-400">Cómo se adaptan las funciones nativas a los estándares web modernos</p>
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-xs text-left">
            <thead>
              <tr className="border-b border-[#232d42] text-slate-400 uppercase text-[10px] tracking-wider font-semibold">
                <th className="py-2.5 px-3">Módulo</th>
                <th className="py-2.5 px-3">Android (Kotlin / Compose)</th>
                <th className="py-2.5 px-3">Web (React / TypeScript)</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#232d42]/60 text-slate-300">
              <tr>
                <td className="py-2.5 px-3 font-semibold text-white">Interfaz de Usuario</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-indigo-400">Jetpack Compose M3</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-teal-400">React 18 + Tailwind / CSS tokens</td>
              </tr>
              <tr>
                <td className="py-2.5 px-3 font-semibold text-white">Cámara y Fotos</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-indigo-400">CameraX + ActivityResultLauncher</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-teal-400">HTML5 getUserMedia() + File Input</td>
              </tr>
              <tr>
                <td className="py-2.5 px-3 font-semibold text-white">Reproducción Video</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-indigo-400">Android VideoView / ExoPlayer</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-teal-400">HTML5 &lt;video&gt; + WebM/MP4</td>
              </tr>
              <tr>
                <td className="py-2.5 px-3 font-semibold text-white">Descargas y Archivos</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-indigo-400">MediaStore + DownloadManager</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-teal-400">Blob API + &lt;a download&gt;</td>
              </tr>
              <tr>
                <td className="py-2.5 px-3 font-semibold text-white">Compartir Contenido</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-indigo-400">Intent.ACTION_SEND + FileProvider</td>
                <td className="py-2.5 px-3 font-mono text-[11px] text-teal-400">navigator.share() + Clipboard API</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      {/* Deployment Instructions */}
      <div className="rounded-2xl border border-[#232d42] bg-[#0e1421] p-5 sm:p-6 space-y-3">
        <h3 className="text-sm font-bold text-white flex items-center gap-2">
          <Server className="w-4 h-4 text-teal-400" />
          <span>Comandos para ejecutar o desplegar la versión web</span>
        </h3>
        <p className="text-xs text-slate-400">
          Desde la carpeta <code className="text-teal-300">/web</code> de este proyecto:
        </p>

        <div className="p-3.5 rounded-xl bg-[#080c14] border border-[#232d42] font-mono text-xs text-teal-300 space-y-1.5 overflow-x-auto">
          <div><span className="text-slate-500"># 1. Instalar dependencias</span></div>
          <div>npm install</div>
          <div><span className="text-slate-500"># 2. Iniciar servidor local de desarrollo</span></div>
          <div>npm run dev</div>
          <div><span className="text-slate-500"># 3. Compilar bundle de producción</span></div>
          <div>npm run build</div>
          <div><span className="text-slate-500"># 4. Desplegar en Firebase Hosting o Vercel</span></div>
          <div>npx firebase deploy --only hosting</div>
        </div>
      </div>
    </div>
  );
};
