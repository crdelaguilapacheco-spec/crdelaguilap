import React from 'react';
import {
  Compass,
  MapPin,
  Film,
  Download,
  Settings,
  Sun,
  Moon,
  Sparkles
} from 'lucide-react';

export type TabKey = 'skills' | 'roadmap' | 'video' | 'downloads' | 'settings';

interface NavigationProps {
  activeTab: TabKey;
  onTabChange: (tab: TabKey) => void;
  isDark: boolean;
  onToggleTheme: () => void;
}

export const Navigation: React.FC<NavigationProps> = ({
  activeTab,
  onTabChange,
  isDark,
  onToggleTheme
}) => {
  const tabs = [
    { key: 'skills' as TabKey, label: 'Explorar', icon: Compass },
    { key: 'roadmap' as TabKey, label: 'Rutas', icon: MapPin },
    { key: 'video' as TabKey, label: 'Estudio Video', icon: Film },
    { key: 'downloads' as TabKey, label: 'Descargas', icon: Download },
    { key: 'settings' as TabKey, label: 'Ajustes', icon: Settings },
  ];

  return (
    <header className="sticky top-0 z-50 border-b border-[#232d42] bg-[#0b0f17]/90 backdrop-blur-md">
      <div className="max-w-6xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between">
        {/* Brand */}
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-teal-500 to-indigo-600 flex items-center justify-center text-white shadow-lg shadow-teal-500/20">
            <Sparkles className="w-5 h-5" />
          </div>
          <div>
            <div className="flex items-center gap-2">
              <span className="font-extrabold text-lg tracking-tight text-white">SkillForge</span>
              <span className="px-1.5 py-0.5 text-[10px] font-bold font-mono uppercase tracking-wider rounded bg-teal-500/10 text-teal-400 border border-teal-500/30">WEB PRO</span>
            </div>
            <p className="text-xs text-slate-400 hidden sm:block">Gemini Skills & Studio de Video IA</p>
          </div>
        </div>

        {/* Center Navigation */}
        <nav className="flex items-center gap-1 sm:gap-2">
          {tabs.map(tab => {
            const Icon = tab.icon;
            const isActive = activeTab === tab.key;
            return (
              <button
                key={tab.key}
                onClick={() => onTabChange(tab.key)}
                className={`flex items-center gap-2 px-3 py-2 rounded-xl text-xs sm:text-sm font-semibold transition-all ${
                  isActive
                    ? 'bg-teal-500/15 text-teal-300 border border-teal-500/30 shadow-sm shadow-teal-500/10'
                    : 'text-slate-400 hover:text-white hover:bg-slate-800/50'
                }`}
              >
                <Icon className="w-4 h-4" />
                <span className="hidden md:inline">{tab.label}</span>
              </button>
            );
          })}
        </nav>

        {/* Theme Toggle */}
        <div className="flex items-center gap-2">
          <button
            onClick={onToggleTheme}
            className="w-9 h-9 rounded-xl border border-[#232d42] flex items-center justify-center text-slate-300 hover:text-white hover:bg-slate-800/60 transition"
            title="Cambiar tema"
          >
            {isDark ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
          </button>
        </div>
      </div>
    </header>
  );
};
