import React from 'react';
import {
  Send,
  MessageCircle,
  Play,
  Music2,
  Compass,
  MapPin,
  Camera,
  Image,
  Mail,
  Calendar,
  StickyNote,
  Calculator,
  Gamepad2,
  Settings,
  Clock,
  Wallet,
  Phone,
  Disc3,
  LucideIcon,
} from 'lucide-react';
import { MockApp } from '../data/mockApps';

interface AppIconProps {
  app: MockApp;
  size?: number;
  className?: string;
}

const ICON_MAP: Record<MockApp['iconKey'], LucideIcon> = {
  telegram: Send,
  whatsapp: MessageCircle,
  youtube: Play,
  spotify: Music2,
  chrome: Compass,
  maps: MapPin,
  camera: Camera,
  photos: Image,
  gmail: Mail,
  calendar: Calendar,
  notes: StickyNote,
  calculator: Calculator,
  discord: Gamepad2,
  settings: Settings,
  clock: Clock,
  wallet: Wallet,
  phone: Phone,
  music: Disc3,
};

export const AppIcon: React.FC<AppIconProps> = ({
  app,
  size = 52,
  className = '',
}) => {
  const IconComponent = ICON_MAP[app.iconKey] || Compass;
  const glyphSize = Math.round(size * 0.48);

  return (
    <div
      className={`app-icon-squircle ${className}`}
      style={{
        width: size,
        height: size,
        background: app.gradient,
        boxShadow: `0 6px 16px -4px ${app.accentColor}66, inset 0 1px 1px rgba(255,255,255,0.35)`,
      }}
    >
      <IconComponent size={glyphSize} strokeWidth={2.2} className="app-icon-svg" />
    </div>
  );
};
