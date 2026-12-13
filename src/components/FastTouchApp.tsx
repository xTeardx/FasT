import React from 'react';
import {
  ArrowLeft,
  Hand,
  Home,
  Palette,
  Scan,
  SlidersHorizontal,
  Sparkles,
} from 'lucide-react';
import {
  describeTriggerZone,
  FastTouchSettings,
  GestureBinding,
  ThemePalette,
} from '../data/defaultGestures';
import { strokesToSvgPath } from '../engine/recognizer';
import { GestureStudio } from './GestureStudio';
import { SettingsModal } from './SettingsModal';

export type FastTouchAppTab = 'dashboard' | 'gestures' | 'settings';

interface FastTouchAppProps {
  activeTab: FastTouchAppTab;
  onChangeTab: (tab: FastTouchAppTab) => void;
  gestures: GestureBinding[];
  settings: FastTouchSettings;
  onChangeSettings: (next: FastTouchSettings) => void;
  onSaveGesture: (gesture: GestureBinding) => void;
  onDeleteGesture: (id: string) => void;
  onResetDefaults: () => void;
  onCloseToHome: () => void;
}

const PALETTE_ORDER: { id: ThemePalette; label: string; color: string }[] = [
  { id: 'lavender', label: 'Лаванда', color: '#D0BCFF' },
  { id: 'blue', label: 'Небо', color: '#A8C7FA' },
  { id: 'sage', label: 'Шалфей', color: '#C4EED0' },
  { id: 'peach', label: 'Персик', color: '#FFB59D' },
];

export const FastTouchApp: React.FC<FastTouchAppProps> = ({
  activeTab,
  onChangeTab,
  gestures,
  settings,
  onChangeSettings,
  onSaveGesture,
  onDeleteGesture,
  onResetDefaults,
  onCloseToHome,
}) => {
  const currentPalette =
    PALETTE_ORDER.find((p) => p.id === settings.themePalette) || PALETTE_ORDER[0];

  const cyclePalette = () => {
    const idx = PALETTE_ORDER.findIndex((p) => p.id === settings.themePalette);
    const next = PALETTE_ORDER[(idx + 1) % PALETTE_ORDER.length];
    onChangeSettings({ ...settings, themePalette: next.id });
  };

  const toggleMode = () => {
    onChangeSettings({
      ...settings,
      selectionMode:
        settings.selectionMode === 'tap' ? 'one-stroke' : 'tap',
    });
  };

  const zoneSummary = describeTriggerZone(settings.triggerZone);

  return (
    <div className="ft-app-shell">
      {/* Top Expressive App Bar */}
      <header className="ft-app-topbar">
        <button
          type="button"
          className="studio-icon-btn"
          onClick={onCloseToHome}
          title="На рабочий стол"
          aria-label="На рабочий стол"
        >
          <ArrowLeft size={18} />
        </button>
        <h2 className="ft-app-title">
          {activeTab === 'dashboard'
            ? 'Fast Touch'
            : activeTab === 'gestures'
            ? 'Жесты'
            : 'Настройки'}
        </h2>
        <div style={{ width: 38 }} />
      </header>

      {/* Tab Content */}
      <div className="ft-app-body">
        {activeTab === 'dashboard' && (
          <div className="ft-dashboard-scroll">
            {/* Hero Master Switch Card */}
            <div
              className={`ft-hero-card ${
                settings.enabled ? 'is-active' : 'is-paused'
              }`}
            >
              <div className="ft-hero-info">
                <div className="ft-hero-badge">
                  <Sparkles size={14} />
                  <span>{settings.enabled ? 'Активен в фоне' : 'На паузе'}</span>
                </div>
                <div className="ft-hero-title">
                  {settings.enabled ? 'Fast Touch включён' : 'Fast Touch выключен'}
                </div>
                <div className="ft-hero-sub">
                  {gestures.length} жеста · Зона: {zoneSummary}
                </div>
              </div>

              <button
                type="button"
                className={`toggle-switch ${settings.enabled ? 'on' : ''}`}
                onClick={() =>
                  onChangeSettings({ ...settings, enabled: !settings.enabled })
                }
                aria-label="Включить или выключить Fast Touch"
              >
                <span className="toggle-knob" />
              </button>
            </div>

            {/* 2x2 Material 3 Expressive Bento Grid */}
            <div className="ft-bento-grid">
              <button
                type="button"
                className="ft-bento-tile"
                onClick={() => onChangeTab('gestures')}
              >
                <div className="ft-bento-icon">
                  <Sparkles size={18} />
                </div>
                <div className="ft-bento-label">Жесты</div>
                <div className="ft-bento-val">{gestures.length} активных</div>
              </button>

              <button
                type="button"
                className="ft-bento-tile"
                onClick={() => onChangeTab('settings')}
              >
                <div className="ft-bento-icon">
                  <Scan size={18} />
                </div>
                <div className="ft-bento-label">Зона</div>
                <div className="ft-bento-val">{zoneSummary}</div>
              </button>

              <button
                type="button"
                className="ft-bento-tile"
                onClick={toggleMode}
              >
                <div className="ft-bento-icon">
                  <Hand size={18} />
                </div>
                <div className="ft-bento-label">Режим</div>
                <div className="ft-bento-val">
                  {settings.selectionMode === 'tap'
                    ? 'Тап по иконке'
                    : 'В одно движение'}
                </div>
              </button>

              <button
                type="button"
                className="ft-bento-tile"
                onClick={cyclePalette}
              >
                <div className="ft-bento-icon">
                  <Palette size={18} />
                </div>
                <div className="ft-bento-label">Палитра</div>
                <div className="ft-bento-val">
                  <span
                    className="ft-bento-dot"
                    style={{ background: currentPalette.color }}
                  />
                  {currentPalette.label}
                </div>
              </button>
            </div>

            {/* Quick Gesture Preview Strip */}
            <div className="ft-section-title">Твои жесты</div>
            <div className="ft-gesture-strip">
              {gestures.map((g) => {
                const path = g.samples[0]
                  ? strokesToSvgPath(g.samples[0], 38, 5)
                  : '';
                return (
                  <button
                    key={g.id}
                    type="button"
                    className="ft-strip-card"
                    onClick={() => onChangeTab('gestures')}
                  >
                    <svg width="34" height="34" viewBox="0 0 38 38">
                      <path
                        d={path}
                        fill="none"
                        stroke={g.accentColor}
                        strokeWidth="2.8"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      />
                    </svg>
                    <span className="ft-strip-name">{g.name}</span>
                    <span className="ft-strip-count">{g.appIds.length} прил.</span>
                  </button>
                );
              })}
            </div>
          </div>
        )}

        {activeTab === 'gestures' && (
          <GestureStudio
            gestures={gestures}
            onSaveGesture={onSaveGesture}
            onDeleteGesture={onDeleteGesture}
            onResetDefaults={onResetDefaults}
            onClose={() => onChangeTab('dashboard')}
            embedded
          />
        )}

        {activeTab === 'settings' && (
          <SettingsModal
            settings={settings}
            onChange={onChangeSettings}
            onClose={() => onChangeTab('dashboard')}
            embedded
          />
        )}
      </div>

      {/* Material 3 Expressive Bottom Navigation Bar */}
      <nav className="ft-bottom-nav" aria-label="Навигация Fast Touch">
        {(
          [
            { id: 'dashboard', label: 'Главная', Icon: Home },
            { id: 'gestures', label: 'Жесты', Icon: Sparkles },
            { id: 'settings', label: 'Настройки', Icon: SlidersHorizontal },
          ] as {
            id: FastTouchAppTab;
            label: string;
            Icon: React.ComponentType<{ size?: number }>;
          }[]
        ).map(({ id, label, Icon }) => {
          const active = activeTab === id;
          return (
            <button
              key={id}
              type="button"
              className={`ft-nav-item ${active ? 'active' : ''}`}
              onClick={() => onChangeTab(id)}
            >
              <span className="ft-nav-pill">
                <Icon size={18} />
              </span>
              <span className="ft-nav-label">{label}</span>
            </button>
          );
        })}
      </nav>
    </div>
  );
};
