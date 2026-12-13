import React, { useRef } from 'react';
import { ArrowLeft, Hand, Palette, Scan, Vibrate } from 'lucide-react';
import {
  FastTouchSettings,
  SelectionMode,
  ThemePalette,
  TriggerZone,
} from '../data/defaultGestures';

interface SettingsModalProps {
  settings: FastTouchSettings;
  onChange: (next: FastTouchSettings) => void;
  onClose: () => void;
  embedded?: boolean;
}

const THEME_PALETTES: {
  id: ThemePalette;
  label: string;
  primary: string;
  container: string;
}[] = [
  { id: 'lavender', label: 'Лаванда', primary: '#D0BCFF', container: '#4F378B' },
  { id: 'blue', label: 'Небо', primary: '#A8C7FA', container: '#1E448A' },
  { id: 'sage', label: 'Шалфей', primary: '#C4EED0', container: '#264D31' },
  { id: 'peach', label: 'Персик', primary: '#FFB59D', container: '#723520' },
];

const ZONE_PRESETS: {
  id: string;
  label: string;
  patch: Partial<TriggerZone>;
}[] = [
  {
    id: 'right',
    label: 'Правый палец',
    patch: { enabled: true, x: 56, y: 48, width: 42, height: 34 },
  },
  {
    id: 'left',
    label: 'Левый палец',
    patch: { enabled: true, x: 2, y: 48, width: 42, height: 34 },
  },
  {
    id: 'bottom',
    label: 'Низ экрана',
    patch: { enabled: true, x: 6, y: 56, width: 88, height: 30 },
  },
  {
    id: 'full',
    label: 'Весь экран',
    patch: { enabled: false },
  },
];

export const SettingsModal: React.FC<SettingsModalProps> = ({
  settings,
  onChange,
  onClose,
  embedded = false,
}) => {
  const previewRef = useRef<HTMLDivElement | null>(null);
  const dragRef = useRef<{
    mode: 'move' | 'resize';
    startX: number;
    startY: number;
    originZone: TriggerZone;
  } | null>(null);

  const update = (patch: Partial<FastTouchSettings>) => {
    onChange({ ...settings, ...patch });
  };

  const updateZone = (patch: Partial<TriggerZone>) => {
    update({
      triggerZone: {
        ...settings.triggerZone,
        ...patch,
      },
    });
  };

  const zone = settings.triggerZone;

  const startBoxDrag = (
    e: React.PointerEvent<HTMLDivElement>,
    mode: 'move' | 'resize'
  ) => {
    e.stopPropagation();
    e.currentTarget.setPointerCapture(e.pointerId);
    dragRef.current = {
      mode,
      startX: e.clientX,
      startY: e.clientY,
      originZone: { ...zone },
    };
  };

  const handleBoxMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const drag = dragRef.current;
    const preview = previewRef.current;
    if (!drag || !preview) return;

    const rect = preview.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return;

    const dxPct = ((e.clientX - drag.startX) / rect.width) * 100;
    const dyPct = ((e.clientY - drag.startY) / rect.height) * 100;

    if (drag.mode === 'move') {
      const nextX = Math.max(
        0,
        Math.min(100 - drag.originZone.width, Math.round(drag.originZone.x + dxPct))
      );
      const nextY = Math.max(
        0,
        Math.min(100 - drag.originZone.height, Math.round(drag.originZone.y + dyPct))
      );
      updateZone({ x: nextX, y: nextY });
    } else {
      const nextW = Math.max(
        18,
        Math.min(100 - drag.originZone.x, Math.round(drag.originZone.width + dxPct))
      );
      const nextH = Math.max(
        15,
        Math.min(100 - drag.originZone.y, Math.round(drag.originZone.height + dyPct))
      );
      updateZone({ width: nextW, height: nextH });
    }
  };

  const handleBoxUp = () => {
    dragRef.current = null;
  };

  return (
    <div className={`studio-screen ${embedded ? 'is-embedded' : ''}`}>
      {!embedded && (
        <header className="studio-header">
          <button type="button" className="studio-icon-btn" onClick={onClose}>
            <ArrowLeft size={18} />
          </button>
          <h3>Настройки Fast Touch</h3>
          <div style={{ width: 32 }} />
        </header>
      )}

      <div className="studio-scroll">
        {/* Pixel Material You Palette */}
        <div className="settings-card">
          <div className="settings-card-title">
            <Palette size={16} />
            <span>Палитра Pixel (Material You)</span>
          </div>
          <div className="palette-grid">
            {THEME_PALETTES.map((pal) => (
              <button
                key={pal.id}
                type="button"
                className={`palette-card-btn ${
                  settings.themePalette === pal.id ? 'active' : ''
                }`}
                onClick={() => update({ themePalette: pal.id })}
              >
                <span
                  className="palette-dual-dot"
                  style={{
                    background: `linear-gradient(135deg, ${pal.primary} 50%, ${pal.container} 50%)`,
                  }}
                />
                <span>{pal.label}</span>
              </button>
            ))}
          </div>
        </div>

        {/* Trigger Zone Configurator */}
        <div className="settings-card">
          <div className="settings-toggle-row" style={{ marginBottom: 10 }}>
            <div className="settings-card-title" style={{ marginBottom: 0 }}>
              <Scan size={16} />
              <span>Зона срабатывания</span>
            </div>
            <button
              type="button"
              className={`toggle-switch ${zone.enabled ? 'on' : ''}`}
              onClick={() => updateZone({ enabled: !zone.enabled })}
              aria-label="Ограничить зоной срабатывания"
            >
              <span className="toggle-knob" />
            </button>
          </div>

          <div className="preset-chips-row">
            {ZONE_PRESETS.map((preset) => {
              const isSelected =
                preset.id === 'full'
                  ? !zone.enabled
                  : zone.enabled &&
                    zone.x === preset.patch.x &&
                    zone.y === preset.patch.y &&
                    zone.width === preset.patch.width &&
                    zone.height === preset.patch.height;

              return (
                <button
                  key={preset.id}
                  type="button"
                  className={`preset-chip ${isSelected ? 'active' : ''}`}
                  onClick={() => updateZone(preset.patch)}
                >
                  {preset.label}
                </button>
              );
            })}
          </div>

          {zone.enabled ? (
            <>
              <div className="zone-editor-stage">
                <div className="zone-editor-preview">
                  <div className="zone-preview-notch" aria-hidden="true" />
                  <div className="zone-preview-dots" aria-hidden="true">
                    {Array.from({ length: 16 }).map((_, idx) => (
                      <span key={idx} className="zone-preview-dot" />
                    ))}
                  </div>
                  <div ref={previewRef} className="zone-editor-bounds">
                    <div
                      className="zone-editor-box"
                      style={{
                        left: `${zone.x}%`,
                        top: `${zone.y}%`,
                        width: `${zone.width}%`,
                        height: `${zone.height}%`,
                      }}
                      onPointerDown={(e) => startBoxDrag(e, 'move')}
                      onPointerMove={handleBoxMove}
                      onPointerUp={handleBoxUp}
                      onPointerCancel={handleBoxUp}
                    >
                      <div
                        className="zone-resize-handle"
                        onPointerDown={(e) => startBoxDrag(e, 'resize')}
                        onPointerMove={handleBoxMove}
                        onPointerUp={handleBoxUp}
                        onPointerCancel={handleBoxUp}
                        title="Потяни, чтобы изменить размер"
                      />
                    </div>
                  </div>
                </div>
              </div>

              <p className="settings-hint">
                Перетаскивай область или тяни за правый нижний угол. Жест
                активируется, если начать его внутри этой зоны.
              </p>
            </>
          ) : (
            <p className="settings-hint">
              Сейчас жесты работают по всей площади экрана.
            </p>
          )}
        </div>

        {/* Selection Mode */}
        <div className="settings-card">
          <div className="settings-card-title">
            <Hand size={16} />
            <span>Режим выбора из облачка</span>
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
                onClick={() => update({ selectionMode: opt.id })}
              >
                {opt.label}
              </button>
            ))}
          </div>
          <p className="settings-hint">
            {settings.selectionMode === 'tap'
              ? 'Нарисовал жест (можно отрывать палец для нескольких штрихов) → появилось облачко → тапнул по иконке.'
              : 'Нарисовал жест → задержал палец → облачко раскрылось → довёл палец до иконки и отпустил.'}
          </p>
        </div>

        {/* Dwell Delay */}
        {settings.selectionMode === 'one-stroke' && (
          <div className="settings-card">
            <div className="settings-card-title">
              <span>Задержка раскрытия: {settings.dwellMs} мс</span>
            </div>
            <input
              type="range"
              min={200}
              max={550}
              step={20}
              value={settings.dwellMs}
              onChange={(e) => update({ dwellMs: Number(e.target.value) })}
              className="settings-slider"
            />
          </div>
        )}

        {/* Haptics */}
        <div className="settings-card settings-toggle-row">
          <div className="settings-card-title" style={{ marginBottom: 0 }}>
            <Vibrate size={16} />
            <span>Виброотклик (на телефоне)</span>
          </div>
          <button
            type="button"
            className={`toggle-switch ${settings.haptics ? 'on' : ''}`}
            onClick={() => update({ haptics: !settings.haptics })}
            aria-label="Переключить виброотклик"
          >
            <span className="toggle-knob" />
          </button>
        </div>
      </div>
    </div>
  );
};
