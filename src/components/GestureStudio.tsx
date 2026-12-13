import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Check,
  Edit3,
  Plus,
  RotateCcw,
  Sparkles,
  Trash2,
} from 'lucide-react';
import { APP_MAP, MOCK_APPS } from '../data/mockApps';
import { GestureBinding } from '../data/defaultGestures';
import {
  computeTotalLength,
  Point,
  strokesToSvgPath,
} from '../engine/recognizer';
import { AppIcon } from './AppIcon';

interface GestureStudioProps {
  gestures: GestureBinding[];
  onSaveGesture: (gesture: GestureBinding) => void;
  onDeleteGesture: (id: string) => void;
  onResetDefaults: () => void;
  onClose: () => void;
  embedded?: boolean;
}

const ACCENT_SWATCHES = [
  '#38BDF8',
  '#A855F7',
  '#34D399',
  '#F472B6',
  '#FBBF24',
  '#60A5FA',
  '#FB7185',
];

export const GestureStudio: React.FC<GestureStudioProps> = ({
  gestures,
  onSaveGesture,
  onDeleteGesture,
  onResetDefaults,
  onClose,
  embedded = false,
}) => {
  const [editingId, setEditingId] = useState<string | null>(null);
  const [isCreating, setIsCreating] = useState(false);

  // Editor form state
  const [name, setName] = useState('');
  const [label, setLabel] = useState('');
  const [accentColor, setAccentColor] = useState(ACCENT_SWATCHES[0]);
  const [selectedAppIds, setSelectedAppIds] = useState<string[]>([
    'telegram',
    'youtube',
  ]);
  const [samples, setSamples] = useState<Point[][][]>([]);
  const [currentStrokes, setCurrentStrokes] = useState<Point[][]>([]);
  const [formError, setFormError] = useState<string | null>(null);

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const isDrawingRef = useRef(false);
  const activeStrokeRef = useRef<Point[]>([]);
  const emaPointRef = useRef<{ x: number; y: number } | null>(null);

  const startCreate = () => {
    setEditingId(null);
    setIsCreating(true);
    setName('');
    setLabel('');
    setAccentColor(ACCENT_SWATCHES[0]);
    setSelectedAppIds(['telegram', 'youtube']);
    setSamples([]);
    setCurrentStrokes([]);
    setFormError(null);
  };

  const startEdit = (g: GestureBinding) => {
    setEditingId(g.id);
    setIsCreating(true);
    setName(g.name);
    setLabel(g.label);
    setAccentColor(g.accentColor);
    setSelectedAppIds([...g.appIds]);
    setSamples(g.samples);
    setCurrentStrokes([]);
    setFormError(null);
  };

  // Draw currentStrokes on studio pad
  useEffect(() => {
    if (!isCreating) return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const width = canvas.clientWidth || 260;
    const height = canvas.clientHeight || 190;
    if (canvas.width !== Math.round(width * dpr)) {
      canvas.width = Math.round(width * dpr);
      canvas.height = Math.round(height * dpr);
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, width, height);

    // Subtle guide grid
    ctx.strokeStyle = 'rgba(255,255,255,0.06)';
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(width / 2, 12);
    ctx.lineTo(width / 2, height - 12);
    ctx.moveTo(12, height / 2);
    ctx.lineTo(width - 12, height / 2);
    ctx.stroke();

    // Render smooth Bézier strokes
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    for (const stroke of currentStrokes) {
      if (stroke.length < 2) continue;
      ctx.beginPath();
      ctx.moveTo(stroke[0].x, stroke[0].y);
      if (stroke.length === 2) {
        ctx.lineTo(stroke[1].x, stroke[1].y);
      } else {
        for (let i = 1; i < stroke.length - 1; i++) {
          const midX = (stroke[i].x + stroke[i + 1].x) / 2;
          const midY = (stroke[i].y + stroke[i + 1].y) / 2;
          ctx.quadraticCurveTo(stroke[i].x, stroke[i].y, midX, midY);
        }
        const last = stroke[stroke.length - 1];
        ctx.lineTo(last.x, last.y);
      }
      ctx.strokeStyle = accentColor;
      ctx.lineWidth = 8;
      ctx.globalAlpha = 0.35;
      ctx.stroke();

      ctx.strokeStyle = '#FFFFFF';
      ctx.lineWidth = 3.5;
      ctx.globalAlpha = 0.98;
      ctx.stroke();
    }
  }, [accentColor, currentStrokes, isCreating]);

  const getPadPoint = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    return {
      x: e.clientX - rect.left,
      y: e.clientY - rect.top,
    };
  };

  const handlePadDown = (e: React.PointerEvent<HTMLCanvasElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    const pt = getPadPoint(e);
    isDrawingRef.current = true;
    emaPointRef.current = pt;
    const newStroke: Point[] = [{ x: pt.x, y: pt.y, strokeId: currentStrokes.length }];
    activeStrokeRef.current = newStroke;
    setCurrentStrokes((prev) => [...prev, newStroke]);
    setFormError(null);
  };

  const handlePadMove = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!isDrawingRef.current) return;
    const rawPt = getPadPoint(e);
    const prevEma = emaPointRef.current || rawPt;
    const sx = prevEma.x + 0.42 * (rawPt.x - prevEma.x);
    const sy = prevEma.y + 0.42 * (rawPt.y - prevEma.y);
    emaPointRef.current = { x: sx, y: sy };

    const stroke = activeStrokeRef.current;
    const last = stroke[stroke.length - 1];
    if (last && Math.hypot(sx - last.x, sy - last.y) < 3.5) return;
    stroke.push({ x: sx, y: sy, strokeId: stroke[0]?.strokeId ?? 0 });
    setCurrentStrokes((prev) => [...prev.slice(0, -1), [...stroke]]);
  };

  const handlePadUp = () => {
    isDrawingRef.current = false;
  };

  const handleClearPad = () => {
    setCurrentStrokes([]);
  };

  const handleAddSample = () => {
    if (computeTotalLength(currentStrokes) < 28) {
      setFormError('Сначала нарисуй фигуру на холсте');
      return;
    }
    setSamples((prev) => [...prev, currentStrokes]);
    setCurrentStrokes([]);
    setFormError(null);
  };

  const toggleApp = (appId: string) => {
    setSelectedAppIds((prev) => {
      if (prev.includes(appId)) {
        return prev.length > 1 ? prev.filter((id) => id !== appId) : prev;
      }
      if (prev.length >= 6) return prev;
      return [...prev, appId];
    });
  };

  const handleSave = () => {
    const trimmedName = name.trim();
    if (!trimmedName) {
      setFormError('Укажи название жеста (например: Игры)');
      return;
    }

    const finalSamples = [...samples];
    if (computeTotalLength(currentStrokes) >= 28) {
      finalSamples.push(currentStrokes);
    }

    if (finalSamples.length === 0) {
      setFormError('Нарисуй жест или иероглиф на холсте');
      return;
    }

    if (selectedAppIds.length === 0) {
      setFormError('Выбери хотя бы 1 приложение');
      return;
    }

    const binding: GestureBinding = {
      id: editingId || `gesture-${Date.now()}`,
      name: trimmedName,
      label: label.trim() || trimmedName.slice(0, 2).toUpperCase(),
      accentColor,
      samples: finalSamples,
      appIds: selectedAppIds,
    };

    onSaveGesture(binding);
    setIsCreating(false);
  };

  const samplePreviews = useMemo(
    () => samples.map((s) => strokesToSvgPath(s, 36, 5)),
    [samples]
  );

  if (isCreating) {
    return (
      <div className="studio-screen">
        <header className="studio-header">
          <button
            type="button"
            className="studio-icon-btn"
            onClick={() => setIsCreating(false)}
          >
            <ArrowLeft size={18} />
          </button>
          <h3>{editingId ? 'Редактировать жест' : 'Новый жест'}</h3>
          <button type="button" className="studio-save-btn" onClick={handleSave}>
            <Check size={16} />
            <span>Сохранить</span>
          </button>
        </header>

        <div className="studio-scroll">
          {formError && <div className="studio-error">{formError}</div>}

          {/* Drawing Canvas */}
          <div className="studio-section">
            <div className="studio-label-row">
              <span>Нарисуй фигуру или иероглиф</span>
              <div className="studio-pad-actions">
                <button
                  type="button"
                  className="studio-mini-btn"
                  onClick={handleAddSample}
                >
                  <Plus size={13} />
                  <span>+ Вариант ({samples.length})</span>
                </button>
                <button
                  type="button"
                  className="studio-mini-btn"
                  onClick={handleClearPad}
                >
                  <RotateCcw size={13} />
                  <span>Очистить</span>
                </button>
              </div>
            </div>

            <canvas
              ref={canvasRef}
              className="studio-draw-pad"
              onPointerDown={handlePadDown}
              onPointerMove={handlePadMove}
              onPointerUp={handlePadUp}
              onPointerCancel={handlePadUp}
            />

            {samplePreviews.length > 0 && (
              <div className="sample-chips-row">
                <span className="sample-chips-label">Сохранённые образцы:</span>
                {samplePreviews.map((path, idx) => (
                  <div key={idx} className="sample-chip">
                    <svg width="28" height="28" viewBox="0 0 36 36">
                      <path
                        d={path}
                        fill="none"
                        stroke={accentColor}
                        strokeWidth="2.5"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      />
                    </svg>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Name & Color */}
          <div className="studio-section studio-row-inputs">
            <div className="input-group flex-1">
              <label>Название</label>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="Например: Игры или Быстрый старт"
                maxLength={20}
              />
            </div>
            <div className="input-group w-20">
              <label>Символ</label>
              <input
                type="text"
                value={label}
                onChange={(e) => setLabel(e.target.value)}
                placeholder="Ж"
                maxLength={3}
              />
            </div>
          </div>

          <div className="studio-section">
            <label className="studio-field-label">Цвет свечения</label>
            <div className="swatch-row">
              {ACCENT_SWATCHES.map((c) => (
                <button
                  key={c}
                  type="button"
                  className={`swatch-btn ${accentColor === c ? 'active' : ''}`}
                  style={{ background: c }}
                  onClick={() => setAccentColor(c)}
                />
              ))}
            </div>
          </div>

          {/* App Picker */}
          <div className="studio-section">
            <div className="studio-label-row">
              <span>Приложения в облачке ({selectedAppIds.length}/6)</span>
            </div>
            <div className="studio-apps-grid">
              {MOCK_APPS.map((app) => {
                const selected = selectedAppIds.includes(app.id);
                return (
                  <button
                    key={app.id}
                    type="button"
                    className={`studio-app-pick ${selected ? 'selected' : ''}`}
                    onClick={() => toggleApp(app.id)}
                  >
                    <AppIcon app={app} size={38} />
                    <span>{app.name}</span>
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className={`studio-screen ${embedded ? 'is-embedded' : ''}`}>
      <header className="studio-header">
        {!embedded ? (
          <button type="button" className="studio-icon-btn" onClick={onClose}>
            <ArrowLeft size={18} />
          </button>
        ) : (
          <div style={{ width: 38 }} />
        )}
        <h3>Студия жестов</h3>
        <button type="button" className="studio-save-btn" onClick={startCreate}>
          <Plus size={16} />
          <span>Новый</span>
        </button>
      </header>

      <div className="studio-scroll">
        <div className="studio-intro">
          <Sparkles size={15} />
          <span>
            Забиндь любую фигуру, букву или иероглиф на набор приложений для
            облачка.
          </span>
        </div>

        <div className="gesture-list">
          {gestures.map((g) => {
            const path = g.samples[0]
              ? strokesToSvgPath(g.samples[0], 44, 6)
              : '';
            return (
              <div key={g.id} className="gesture-list-card">
                <div
                  className="gesture-preview-box"
                  style={{ borderColor: `${g.accentColor}55` }}
                >
                  <svg width="44" height="44" viewBox="0 0 44 44">
                    <path
                      d={path}
                      fill="none"
                      stroke={g.accentColor}
                      strokeWidth="3"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                    />
                  </svg>
                </div>

                <div className="gesture-card-info">
                  <div className="gesture-card-title">{g.name}</div>
                  <div className="gesture-card-apps">
                    {g.appIds.map((id) => {
                      const app = APP_MAP[id];
                      if (!app) return null;
                      return (
                        <span key={id} className="mini-app-pill">
                          {app.name}
                        </span>
                      );
                    })}
                  </div>
                </div>

                <div className="gesture-card-actions">
                  <button
                    type="button"
                    className="studio-icon-btn"
                    onClick={() => startEdit(g)}
                    title="Редактировать"
                  >
                    <Edit3 size={15} />
                  </button>
                  {gestures.length > 1 && (
                    <button
                      type="button"
                      className="studio-icon-btn danger"
                      onClick={() => onDeleteGesture(g.id)}
                      title="Удалить"
                    >
                      <Trash2 size={15} />
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </div>

        <button
          type="button"
          className="studio-reset-btn"
          onClick={onResetDefaults}
        >
          <RotateCcw size={14} />
          <span>Сбросить жесты по умолчанию</span>
        </button>
      </div>
    </div>
  );
};
