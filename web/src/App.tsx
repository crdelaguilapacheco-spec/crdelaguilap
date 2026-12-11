import React, { useState, useEffect } from 'react';
import { Navigation, TabKey } from './components/Navigation';
import { SkillsExplorerTab } from './components/SkillsExplorerTab';
import { RoadmapTab } from './components/RoadmapTab';
import { VideoStudioTab } from './components/VideoStudioTab';
import { DownloadsTab } from './components/DownloadsTab';
import { SettingsTab } from './components/SettingsTab';
import { GeminiSkillInfo } from './types';

export const App: React.FC = () => {
  const [activeTab, setActiveTab] = useState<TabKey>('skills');
  const [isDark, setIsDark] = useState(true);
  const [toastMessage, setToastMessage] = useState<string | null>(null);
  const [videoPromptPreset, setVideoPromptPreset] = useState<string | undefined>(undefined);

  useEffect(() => {
    if (isDark) {
      document.documentElement.classList.remove('light');
    } else {
      document.documentElement.classList.add('light');
    }
  }, [isDark]);

  const showNotification = (msg: string) => {
    setToastMessage(msg);
    setTimeout(() => {
      setToastMessage(current => (current === msg ? null : current));
    }, 3200);
  };

  const handleAnimateSkill = (skill: GeminiSkillInfo) => {
    setVideoPromptPreset(`Demostración técnica de ${skill.title}: ${skill.summary}`);
    setActiveTab('video');
    showNotification(`Parámetros de ${skill.title} transferidos al Estudio de Video.`);
  };

  return (
    <div className={`min-h-screen flex flex-col ${isDark ? 'bg-[#0b0f17] text-slate-100' : 'bg-slate-50 text-slate-900'}`}>
      <Navigation
        activeTab={activeTab}
        onTabChange={setActiveTab}
        isDark={isDark}
        onToggleTheme={() => setIsDark(!isDark)}
      />

      <main className="flex-1 max-w-6xl w-full mx-auto px-4 sm:px-6 py-6 sm:py-8">
        {activeTab === 'skills' && (
          <SkillsExplorerTab
            onNotify={showNotification}
            onAnimateSkill={handleAnimateSkill}
          />
        )}
        {activeTab === 'roadmap' && (
          <RoadmapTab onNotify={showNotification} />
        )}
        {activeTab === 'video' && (
          <VideoStudioTab
            onNotify={showNotification}
            initialPrompt={videoPromptPreset}
          />
        )}
        {activeTab === 'downloads' && (
          <DownloadsTab onNotify={showNotification} />
        )}
        {activeTab === 'settings' && (
          <SettingsTab onNotify={showNotification} />
        )}
      </main>

      {/* Floating Notification Toast */}
      {toastMessage && (
        <div className="fixed bottom-6 right-6 z-50 max-w-sm px-4 py-3 rounded-xl bg-slate-900/95 border border-teal-500/40 text-white text-xs font-medium shadow-xl shadow-black/50 backdrop-blur-md animate-fade-in flex items-center gap-2.5">
          <span className="w-2 h-2 rounded-full bg-teal-400 animate-ping" />
          <span>{toastMessage}</span>
        </div>
      )}
    </div>
  );
};
export default App;
