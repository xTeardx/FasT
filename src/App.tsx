import React, { useEffect, useRef, useState } from 'react';
import { Hand, Plus, RotateCcw, Scan, Sparkles } from 'lucide-react';
import {
  DEFAULT_GESTURES,
  describeTriggerZone,
  FastTouchSettings,
  GestureBinding,
  loadGestures,
  loadSettings,
  saveGestures,
  saveSettings,
  SelectionMode,
  ThemePalette,
} from './data/defaultGestures';
import { APP_MAP, MockApp } from './data/mockApps';
import { strokesToSvgPath } from './engine/recognizer';
import { PhoneHome } from './components/PhoneHome';
import { GestureOverlay } from './components/GestureOverlay';
import { AppLaunchScreen } from './components/AppLaunchScreen';
import { FastTouchApp, FastTouchAppTab } from './components/FastTouchApp';

type ActiveScreen = 'home' | 'app' | 'launched';

const PALETTE_DOTS: { id: ThemePalette; color: string; label: string }[] = [
  { id: 'lavender', color: '#D0BCFF', label: 'Лаванда' },
  { id: 'blue', color: '#A8C7FA', label: 'Небо' },
  { id: 'sage', color: '#C4EED0', label: 'Шалфей' },
  { id: 'peach', color: '#FFB59D', label: 'Персик' },
];

export const App: React.FC = () => {
  const screenRef = useRef<HTMLDivElement>(null);

  const [gestures, setGestures] = useState<GestureBinding[]>(loadGestures);
  const [settings, setSettings] = useState<FastTouchSettings>(loadSettings);
  const [screen, setScreen] = useState<ActiveScreen>('home');
  const [appTab, setAppTab] = useState<FastTouchAppTab>('dashboard');
  const [launchedApp, setLaunchedApp] = useState<MockApp | null>(null);

  useEffect(() => {
    saveGestures(gestures);
  }, [gestures]);

  useEffect(() => {
    saveSettings(settings);
  }, [settings]);

  const handleLaunchApp = (app: MockApp) => {
    setLaunchedApp(app);
    setScreen('launched');
  };

  const handleSaveGesture = (binding: GestureBinding) => {
    setGestures((prev) => {
      const exists = prev.some((g) => g.id === binding.id);
      return exists
        ? prev.map((g) => (g.id === binding.id ? binding : g))
        : [...prev, binding];
    });
  };

  const handleDeleteGesture = (id: string) => {
    setGestures((prev) => prev.filter((g) => g.id !== id));
  };

  const handleResetDefaults = () => {
    setGestures(DEFAULT_GESTURES);
  };

  const gesturesEnabled = screen !== 'app' && settings.enabled;

  const openAppTab = (tab: FastTouchAppTab) => {
    setAppTab(tab);
    setScreen('app');
  };

  return (
    <div className="app-shell" data-theme={settings.themePalette}>
      {/* Pixel 10 Phone Stage */}
      <main className="phone-stage">
        <div className="pixel-device-frame">
          <div ref={screenRef} className="pixel-screen">
            {screen === 'home' && (
              <PhoneHome
                onLaunchApp={handleLaunchApp}
                onOpenFastTouchApp={() => openAppTab('dashboard')}
                onOpenStudio={() => openAppTab('gestures')}
                onOpenSettings={() => openAppTab('settings')}
              />
            )}

            {screen === 'app' && (
              <FastTouchApp
                activeTab={appTab}
                onChangeTab={setAppTab}
                gestures={gestures}
                settings={settings}
                onChangeSettings={setSettings}
                onSaveGesture={handleSaveGesture}
                onDeleteGesture={handleDeleteGesture}
                onResetDefaults={handleResetDefaults}
                onCloseToHome={() => setScreen('home')}
              />
            )}

            {screen === 'launched' && launchedApp && (
              <AppLaunchScreen
                app={launchedApp}
                onBack={() => {
                  setLaunchedApp(null);
                  setScreen('home');
                }}
              />
            )}

            {/* Silent Background Ambient Gesture Layer */}
            <GestureOverlay
              screenRef={screenRef}
              gestures={gestures}
              settings={settings}
              enabled={gesturesEnabled}
              onLaunchApp={handleLaunchApp}
            />
          </div>
        </div>
      </main>

      {/* Desktop Side Control & Reference Panel */}
      <aside className="desktop-panel">
        <div className="panel-brand-row">
          <div className="panel-brand">
            <div className="panel-logo">
              <Sparkles size={18} />
            </div>
            <div>
              <h1>Fast Touch</h1>
              <p>Material 3 Expressive · Pixel 10</p>
            </div>
          </div>

          <div className="panel-palette-dots" title="Палитра Pixel">
            {PALETTE_DOTS.map((p) => (
              <button
                key={p.id}
                type="button"
                className={`panel-dot-btn ${
                  settings.themePalette === p.id ? 'active' : ''
                }`}
                style={{ background: p.color }}
                onClick={() =>
                  setSettings((s) => ({ ...s, themePalette: p.id }))
                }
                title={p.label}
                aria-label={`Палитра ${p.label}`}
              />
            ))}
          </div>
        </div>

        <div className="panel-card">
          <div className="panel-card-title">
            <Sparkles size={15} />
            <span>Как пользоваться</span>
          </div>
          <p className="panel-hint" style={{ marginTop: 0 }}>
            Просто нарисуй жест прямо по экрану телефона. Можно отрывать палец
            между штрихами — например, <strong>↓</strong> затем <strong>←</strong>{' '}
            или <strong>↓</strong> затем <strong>→</strong>. Обычный тап по
            иконке запускает приложение как обычно.
          </p>
        </div>

        <div className="panel-card">
          <div className="panel-card-header-row">
            <div className="panel-card-title" style={{ marginBottom: 0 }}>
              <Scan size={15} />
              <span>Зона срабатывания</span>
            </div>
            <button
              type="button"
              className="panel-link-btn"
              onClick={() => openAppTab('settings')}
            >
              <span>Настроить</span>
            </button>
          </div>
          <p className="panel-hint" style={{ marginTop: 0 }}>
            {settings.triggerZone.enabled
              ? `Активна зона «${describeTriggerZone(
                  settings.triggerZone
                )}» — жесты начинаются только внутри неё.`
              : 'Жесты активны по всему экрану.'}
          </p>
        </div>

        <div className="panel-actions-row">
          <button
            type="button"
            className="panel-primary-btn"
            onClick={() => openAppTab('dashboard')}
          >
            <Sparkles size={15} />
            <span>Открыть Fast Touch</span>
          </button>
          <button
            type="button"
            className="panel-secondary-btn"
            onClick={() => openAppTab('gestures')}
          >
            <Plus size={15} />
            <span>Студия</span>
          </button>
        </div>

        {/* Mode Switcher */}
        <div className="panel-card">
          <div className="panel-card-title">
            <Hand size={15} />
            <span>Режим выбора приложения</span>
          </div>
          <div className="segmented-control">
            {(
              [
                { id: 'tap', label: 'Тап по иконке' },
                { id: 'one-stroke', label: 'В одно движение' },
              ] as { id: SelectionMode; label: string }[]
            ).map((opt) => (
              <button
                key={opt.id}
                type="button"
                className={`segment-btn ${
                  settings.selectionMode === opt.id ? 'active' : ''
                }`}
                onClick={() =>
                  setSettings((s) => ({ ...s, selectionMode: opt.id }))
                }
              >
                {opt.label}
              </button>
            ))}
          </div>
          <p className="panel-hint">
            {settings.selectionMode === 'tap'
              ? 'Нарисовал фигуру (в один или несколько штрихов) → появилось облачко → нажал на иконку.'
              : 'Нарисовал фигуру и задержал палец на 0.3с → облачко раскрылось → довёл до иконки и отпустил.'}
          </p>
        </div>

        {/* Active Gestures Reference */}
        <div className="panel-card">
          <div className="panel-card-header-row">
            <div className="panel-card-title" style={{ marginBottom: 0 }}>
              <span>Активные жесты ({gestures.length})</span>
            </div>
            <button
              type="button"
              className="panel-link-btn"
              onClick={handleResetDefaults}
              title="Сбросить жесты по умолчанию"
            >
              <RotateCcw size={13} />
              <span>Сброс</span>
            </button>
          </div>

          <div className="panel-gestures-grid">
            {gestures.map((g) => {
              const path = g.samples[0]
                ? strokesToSvgPath(g.samples[0], 40, 5)
                : '';
              return (
                <div key={g.id} className="panel-gesture-item">
                  <div
                    className="panel-gesture-glyph"
                    style={{ borderColor: `${g.accentColor}55` }}
                  >
                    <svg width="38" height="38" viewBox="0 0 40 40">
                      <path
                        d={path}
                        fill="none"
                        stroke={g.accentColor}
                        strokeWidth="2.8"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      />
                    </svg>
                  </div>
                  <div className="panel-gesture-meta">
                    <div className="panel-gesture-name">
                      {g.name}{' '}
                      <span className="panel-gesture-badge">{g.label}</span>
                    </div>
                    <div className="panel-gesture-apps">
                      {g.appIds
                        .map((id) => APP_MAP[id]?.name)
                        .filter(Boolean)
                        .join(' · ')}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      </aside>
    </div>
  );
};

export default App;
