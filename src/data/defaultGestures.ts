import { Point } from '../engine/recognizer';

export type SelectionMode = 'tap' | 'one-stroke';
export type ThemePalette = 'lavender' | 'blue' | 'sage' | 'peach';

export interface TriggerZone {
  enabled: boolean;
  x: number;
  y: number;
  width: number;
  height: number;
  showOutline: boolean;
}

export interface FastTouchSettings {
  enabled: boolean;
  selectionMode: SelectionMode;
  dwellMs: number;
  haptics: boolean;
  themePalette: ThemePalette;
  triggerZone: TriggerZone;
}

export interface GestureBinding {
  id: string;
  name: string;
  label: string;
  accentColor: string;
  samples: Point[][][];
  appIds: string[];
}

export const DEFAULT_SETTINGS: FastTouchSettings = {
  enabled: true,
  selectionMode: 'tap',
  dwellMs: 320,
  haptics: true,
  themePalette: 'lavender',
  triggerZone: {
    enabled: true,
    x: 56,
    y: 48,
    width: 42,
    height: 34,
    showOutline: false,
  },
};

function line(
  x1: number,
  y1: number,
  x2: number,
  y2: number,
  strokeId: number,
  steps: number = 14
): Point[] {
  const pts: Point[] = [];
  for (let i = 0; i <= steps; i++) {
    const t = i / steps;
    pts.push({
      x: x1 + (x2 - x1) * t,
      y: y1 + (y2 - y1) * t,
      strokeId,
    });
  }
  return pts;
}

function circle(
  cx: number,
  cy: number,
  r: number,
  clockwise: boolean,
  strokeId: number,
  steps: number = 32
): Point[] {
  const pts: Point[] = [];
  const startAngle = -Math.PI / 2;
  for (let i = 0; i <= steps; i++) {
    const t = i / steps;
    const angle = clockwise
      ? startAngle + t * Math.PI * 2
      : startAngle - t * Math.PI * 2;
    pts.push({
      x: cx + Math.cos(angle) * r,
      y: cy + Math.sin(angle) * r,
      strokeId,
    });
  }
  return pts;
}

export const DEFAULT_GESTURES: GestureBinding[] = [
  {
    id: 'gesture-t',
    name: 'Мессенджеры',
    label: 'T',
    accentColor: '#38BDF8',
    appIds: ['telegram', 'whatsapp', 'discord', 'phone'],
    samples: [
      [line(10, 10, 90, 10, 0), line(50, 10, 50, 95, 1)],
      [
        [
          ...line(10, 10, 90, 10, 0, 10),
          ...line(90, 10, 50, 10, 0, 6),
          ...line(50, 10, 50, 95, 0, 12),
        ],
      ],
    ],
  },
  {
    id: 'gesture-down-left',
    name: 'Медиа',
    label: '↓←',
    accentColor: '#A855F7',
    appIds: ['youtube', 'spotify', 'camera', 'photos'],
    samples: [
      // Stroke 1: down, Stroke 2: left (connected corner)
      [line(82, 12, 82, 86, 0), line(82, 86, 14, 86, 1)],
      // Stroke 1: down, Stroke 2: left (drawn in center)
      [line(50, 14, 50, 86, 0), line(84, 50, 16, 50, 1)],
    ],
  },
  {
    id: 'gesture-down-right',
    name: 'Работа',
    label: '↓→',
    accentColor: '#34D399',
    appIds: ['gmail', 'calendar', 'notes', 'calculator'],
    samples: [
      // Stroke 1: down, Stroke 2: right (connected corner)
      [line(18, 12, 18, 86, 0), line(18, 86, 86, 86, 1)],
      // Stroke 1: down, Stroke 2: right (drawn in center)
      [line(50, 14, 50, 86, 0), line(16, 50, 84, 50, 1)],
    ],
  },
  {
    id: 'gesture-o',
    name: 'Навигация',
    label: 'O',
    accentColor: '#F472B6',
    appIds: ['chrome', 'maps', 'wallet', 'settings'],
    samples: [
      [circle(50, 50, 40, true, 0)],
      [circle(50, 50, 40, false, 0)],
    ],
  },
];

export function describeTriggerZone(zone: TriggerZone): string {
  if (!zone.enabled) return 'Весь экран';
  if (zone.x === 56 && zone.y === 48 && zone.width === 42 && zone.height === 34) {
    return 'Правый палец';
  }
  if (zone.x === 2 && zone.y === 48 && zone.width === 42 && zone.height === 34) {
    return 'Левый палец';
  }
  if (zone.x === 6 && zone.y === 56 && zone.width === 88 && zone.height === 30) {
    return 'Низ экрана';
  }
  return 'Своя область';
}

const GESTURES_STORAGE_KEY = 'fast_touch_gestures_v2';
const SETTINGS_STORAGE_KEY = 'fast_touch_settings_v2';

export function loadGestures(): GestureBinding[] {
  try {
    const raw = localStorage.getItem(GESTURES_STORAGE_KEY);
    if (!raw) return DEFAULT_GESTURES;
    const parsed = JSON.parse(raw);
    if (Array.isArray(parsed) && parsed.length > 0) {
      return parsed;
    }
  } catch {
    // ignore corrupted storage
  }
  return DEFAULT_GESTURES;
}

export function saveGestures(gestures: GestureBinding[]): void {
  try {
    localStorage.setItem(GESTURES_STORAGE_KEY, JSON.stringify(gestures));
  } catch {
    // ignore storage quota errors
  }
}

export function loadSettings(): FastTouchSettings {
  try {
    const raw = localStorage.getItem(SETTINGS_STORAGE_KEY);
    if (!raw) return DEFAULT_SETTINGS;
    const parsed = JSON.parse(raw);
    return {
      ...DEFAULT_SETTINGS,
      ...parsed,
      enabled: parsed?.enabled ?? DEFAULT_SETTINGS.enabled,
      themePalette: parsed?.themePalette || DEFAULT_SETTINGS.themePalette,
      triggerZone: {
        ...DEFAULT_SETTINGS.triggerZone,
        ...(parsed?.triggerZone || {}),
      },
    };
  } catch {
    return DEFAULT_SETTINGS;
  }
}

export function saveSettings(settings: FastTouchSettings): void {
  try {
    localStorage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(settings));
  } catch {
    // ignore
  }
}
