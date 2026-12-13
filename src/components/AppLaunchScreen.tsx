import React from 'react';
import { ArrowLeft, CheckCircle2, Sparkles } from 'lucide-react';
import { MockApp } from '../data/mockApps';
import { AppIcon } from './AppIcon';

interface AppLaunchScreenProps {
  app: MockApp;
  onBack: () => void;
}

export const AppLaunchScreen: React.FC<AppLaunchScreenProps> = ({
  app,
  onBack,
}) => {
  return (
    <div
      className="app-launch-screen"
      style={{
        background: `radial-gradient(circle at 50% 35%, ${app.accentColor}33 0%, #090b12 72%)`,
      }}
    >
      <div className="launch-card">
        <div className="launch-icon-glow" style={{ background: app.accentColor }} />
        <AppIcon app={app} size={84} className="launch-icon-main" />
        <h2 className="launch-app-title">{app.name}</h2>
        <div className="launch-badge">
          <Sparkles size={14} />
          <span>Запущено через Fast Touch</span>
        </div>
        <p className="launch-desc">
          <CheckCircle2 size={14} />
          <span>Открыто одним движением большого пальца ({app.category})</span>
        </p>

        <button type="button" className="launch-back-btn" onClick={onBack}>
          <ArrowLeft size={16} />
          <span>Вернуться на экран</span>
        </button>
      </div>
    </div>
  );
};
