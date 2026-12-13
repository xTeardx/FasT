import React from 'react';
import {
  Search,
  Sparkles,
  SlidersHorizontal,
  Wifi,
  BatteryCharging,
  Signal,
} from 'lucide-react';
import { MOCK_APPS, MockApp } from '../data/mockApps';
import { AppIcon } from './AppIcon';

interface PhoneHomeProps {
  onLaunchApp: (app: MockApp) => void;
  onOpenFastTouchApp: () => void;
  onOpenStudio: () => void;
  onOpenSettings: () => void;
}

export const PhoneHome: React.FC<PhoneHomeProps> = ({
  onLaunchApp,
  onOpenFastTouchApp,
  onOpenStudio,
  onOpenSettings,
}) => {
  const topReachApps = MOCK_APPS.slice(0, 15);
  const dockApps = [
    MOCK_APPS.find((a) => a.id === 'phone')!,
    MOCK_APPS.find((a) => a.id === 'chrome')!,
    MOCK_APPS.find((a) => a.id === 'telegram')!,
    MOCK_APPS.find((a) => a.id === 'camera')!,
  ].filter(Boolean);

  return (
    <div className="phone-home">
      <div className="pixel-wallpaper" aria-hidden="true" />

      {/* Android Status Bar */}
      <header className="android-status-bar">
        <span className="status-time">22:55</span>
        <div className="pixel-camera-cutout" aria-hidden="true" />
        <div className="status-icons">
          <Signal size={13} strokeWidth={2.2} />
          <Wifi size={13} strokeWidth={2.2} />
          <BatteryCharging size={14} strokeWidth={2.2} />
        </div>
      </header>

      {/* Main Home Content */}
      <div className="home-scroll-area">
        <div className="pixel-glance-row">
          <div>
            <div className="pixel-glance-date">Сб, 12 дек</div>
            <div className="pixel-glance-sub">
              Нарисуй жест в зоне срабатывания
            </div>
          </div>
          <div className="pixel-weather-pill" aria-hidden="true">
            <span className="weather-sun-dot" />
            <span>22°</span>
          </div>
        </div>

        <div className="home-app-grid">
          <button
            type="button"
            className="home-app-tile"
            onClick={onOpenFastTouchApp}
          >
            <div className="ft-home-icon">
              <Sparkles size={24} strokeWidth={2.3} />
            </div>
            <span className="home-app-label">Fast Touch</span>
          </button>

          {topReachApps.map((app) => (
            <button
              key={app.id}
              type="button"
              className="home-app-tile"
              onClick={() => onLaunchApp(app)}
            >
              <AppIcon app={app} size={50} />
              <span className="home-app-label">{app.name}</span>
            </button>
          ))}
        </div>
      </div>

      {/* Pixel Bottom Area */}
      <div className="home-bottom-cluster">
        <div className="pixel-search-pill">
          <Search size={16} className="search-pill-icon" />
          <span className="search-pill-text">Pixel Search</span>
          <button
            type="button"
            data-no-gesture="true"
            className="pill-action-btn"
            onClick={onOpenStudio}
            title="Студия жестов"
          >
            <Sparkles size={15} />
            <span>Жесты</span>
          </button>
          <button
            type="button"
            data-no-gesture="true"
            className="pill-action-btn icon-only"
            onClick={onOpenSettings}
            title="Настройки"
          >
            <SlidersHorizontal size={15} />
          </button>
        </div>

        <div className="home-dock">
          {dockApps.map((app) => (
            <button
              key={app.id}
              type="button"
              className="dock-app-btn"
              onClick={() => onLaunchApp(app)}
              title={app.name}
            >
              <AppIcon app={app} size={48} />
            </button>
          ))}
        </div>

        <div className="android-nav-pill" aria-hidden="true" />
      </div>
    </div>
  );
};
