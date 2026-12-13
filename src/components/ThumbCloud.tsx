import React, { useMemo } from 'react';
import { APP_MAP, MockApp } from '../data/mockApps';
import { GestureBinding } from '../data/defaultGestures';
import { AppIcon } from './AppIcon';

interface ThumbCloudProps {
  gesture: GestureBinding;
  anchorX: number;
  anchorY: number;
  containerWidth: number;
  containerHeight: number;
  hoveredAppId: string | null;
  oneStrokeActive: boolean;
  onSelectApp: (app: MockApp) => void;
}

const EDGE_PADDING = 14;

export const ThumbCloud: React.FC<ThumbCloudProps> = ({
  gesture,
  anchorX,
  anchorY,
  containerWidth,
  containerHeight,
  hoveredAppId,
  oneStrokeActive,
  onSelectApp,
}) => {
  const apps = useMemo(
    () =>
      gesture.appIds
        .map((id) => APP_MAP[id])
        .filter((a): a is MockApp => Boolean(a)),
    [gesture.appIds]
  );

  const isSingleRow = apps.length <= 4;
  const cols = isSingleRow ? Math.max(1, apps.length) : 3;
  const rows = isSingleRow ? 1 : Math.ceil(apps.length / 3);

  const cloudWidth = isSingleRow
    ? Math.min(containerWidth - EDGE_PADDING * 2, apps.length * 52 + 22)
    : Math.min(containerWidth - EDGE_PADDING * 2, 186);
  const cloudHeight = isSingleRow ? 62 : rows * 52 + 22;

  const left = useMemo(() => {
    const rawLeft = anchorX - cloudWidth / 2;
    return Math.max(
      EDGE_PADDING,
      Math.min(containerWidth - cloudWidth - EDGE_PADDING, rawLeft)
    );
  }, [anchorX, cloudWidth, containerWidth]);

  const top = useMemo(() => {
    const preferredTop = anchorY - cloudHeight - 16;
    return Math.max(
      54,
      Math.min(containerHeight - cloudHeight - EDGE_PADDING - 16, preferredTop)
    );
  }, [anchorY, cloudHeight, containerHeight]);

  const hoveredApp = hoveredAppId ? APP_MAP[hoveredAppId] : null;

  return (
    <div
      className={`thumb-cloud-wrapper ${isSingleRow ? 'is-pill' : 'is-grid'}`}
      data-no-gesture="true"
      style={{
        left,
        top,
        width: cloudWidth,
      }}
      onPointerDown={(e) => e.stopPropagation()}
    >
      {oneStrokeActive && hoveredApp && (
        <div className="cloud-hover-pill">{hoveredApp.name}</div>
      )}

      <div
        className="thumb-cloud-grid"
        style={{
          gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))`,
        }}
      >
        {apps.map((app, index) => {
          const isHovered = hoveredAppId === app.id;
          return (
            <button
              key={app.id}
              type="button"
              data-cloud-app-id={app.id}
              className={`cloud-app-item ${isHovered ? 'is-hovered' : ''}`}
              style={{
                animationDelay: `${index * 22}ms`,
              }}
              onClick={() => onSelectApp(app)}
              title={app.name}
              aria-label={app.name}
            >
              <AppIcon app={app} size={44} />
            </button>
          );
        })}
      </div>
    </div>
  );
};
