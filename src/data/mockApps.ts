export interface MockApp {
  id: string;
  name: string;
  category: string;
  accentColor: string;
  gradient: string;
  iconKey:
    | 'telegram'
    | 'whatsapp'
    | 'youtube'
    | 'spotify'
    | 'chrome'
    | 'maps'
    | 'camera'
    | 'photos'
    | 'gmail'
    | 'calendar'
    | 'notes'
    | 'calculator'
    | 'discord'
    | 'settings'
    | 'clock'
    | 'wallet'
    | 'phone'
    | 'music';
}

export const MOCK_APPS: MockApp[] = [
  {
    id: 'telegram',
    name: 'Telegram',
    category: 'Общение',
    accentColor: '#2AABEE',
    gradient: 'linear-gradient(135deg, #37AEE2 0%, #1E96C8 100%)',
    iconKey: 'telegram',
  },
  {
    id: 'whatsapp',
    name: 'WhatsApp',
    category: 'Общение',
    accentColor: '#25D366',
    gradient: 'linear-gradient(135deg, #42EB81 0%, #16A34A 100%)',
    iconKey: 'whatsapp',
  },
  {
    id: 'discord',
    name: 'Discord',
    category: 'Общение',
    accentColor: '#5865F2',
    gradient: 'linear-gradient(135deg, #6E7BFF 0%, #4752C4 100%)',
    iconKey: 'discord',
  },
  {
    id: 'phone',
    name: 'Телефон',
    category: 'Связь',
    accentColor: '#34A853',
    gradient: 'linear-gradient(135deg, #4ADE80 0%, #15803D 100%)',
    iconKey: 'phone',
  },
  {
    id: 'youtube',
    name: 'YouTube',
    category: 'Медиа',
    accentColor: '#FF0033',
    gradient: 'linear-gradient(135deg, #FF3355 0%, #CC0022 100%)',
    iconKey: 'youtube',
  },
  {
    id: 'spotify',
    name: 'Spotify',
    category: 'Музыка',
    accentColor: '#1DB954',
    gradient: 'linear-gradient(135deg, #1ED760 0%, #15803D 100%)',
    iconKey: 'spotify',
  },
  {
    id: 'camera',
    name: 'Камера',
    category: 'Фото',
    accentColor: '#60A5FA',
    gradient: 'linear-gradient(135deg, #3B82F6 0%, #1D4ED8 100%)',
    iconKey: 'camera',
  },
  {
    id: 'photos',
    name: 'Фото',
    category: 'Фото',
    accentColor: '#F59E0B',
    gradient: 'linear-gradient(135deg, #FBBF24 0%, #EA580C 100%)',
    iconKey: 'photos',
  },
  {
    id: 'gmail',
    name: 'Gmail',
    category: 'Работа',
    accentColor: '#EA4335',
    gradient: 'linear-gradient(135deg, #F87171 0%, #DC2626 100%)',
    iconKey: 'gmail',
  },
  {
    id: 'calendar',
    name: 'Календарь',
    category: 'Работа',
    accentColor: '#4285F4',
    gradient: 'linear-gradient(135deg, #60A5FA 0%, #2563EB 100%)',
    iconKey: 'calendar',
  },
  {
    id: 'notes',
    name: 'Заметки',
    category: 'Работа',
    accentColor: '#FACC15',
    gradient: 'linear-gradient(135deg, #FDE047 0%, #CA8A04 100%)',
    iconKey: 'notes',
  },
  {
    id: 'calculator',
    name: 'Калькулятор',
    category: 'Утилиты',
    accentColor: '#38BDF8',
    gradient: 'linear-gradient(135deg, #38BDF8 0%, #0284C7 100%)',
    iconKey: 'calculator',
  },
  {
    id: 'chrome',
    name: 'Chrome',
    category: 'Браузер',
    accentColor: '#4285F4',
    gradient: 'linear-gradient(135deg, #60A5FA 0%, #34A853 100%)',
    iconKey: 'chrome',
  },
  {
    id: 'maps',
    name: 'Карты',
    category: 'Навигация',
    accentColor: '#34A853',
    gradient: 'linear-gradient(135deg, #4ADE80 0%, #0D9488 100%)',
    iconKey: 'maps',
  },
  {
    id: 'wallet',
    name: 'Кошелёк',
    category: 'Финансы',
    accentColor: '#A855F7',
    gradient: 'linear-gradient(135deg, #C084FC 0%, #7E22CE 100%)',
    iconKey: 'wallet',
  },
  {
    id: 'settings',
    name: 'Настройки',
    category: 'Система',
    accentColor: '#94A3B8',
    gradient: 'linear-gradient(135deg, #64748B 0%, #334155 100%)',
    iconKey: 'settings',
  },
  {
    id: 'clock',
    name: 'Часы',
    category: 'Утилиты',
    accentColor: '#818CF8',
    gradient: 'linear-gradient(135deg, #818CF8 0%, #4F46E5 100%)',
    iconKey: 'clock',
  },
  {
    id: 'music',
    name: 'YT Music',
    category: 'Музыка',
    accentColor: '#F43F5E',
    gradient: 'linear-gradient(135deg, #FB7185 0%, #E11D48 100%)',
    iconKey: 'music',
  },
];

export const APP_MAP: Record<string, MockApp> = Object.fromEntries(
  MOCK_APPS.map((app) => [app.id, app])
);
