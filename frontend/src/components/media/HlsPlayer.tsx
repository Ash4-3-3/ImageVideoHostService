'use client';

import { useEffect, useRef, useState } from 'react';
import Hls from 'hls.js';

interface HlsPlayerProps {
  src: string;
  poster?: string;
}

export default function HlsPlayer({ src, poster }: HlsPlayerProps) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const hlsRef = useRef<Hls | null>(null);
  const [levels, setLevels] = useState<{ height: number; bitrate: number }[]>([]);
  const [currentLevel, setCurrentLevel] = useState(-1);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    if (Hls.isSupported()) {
      const hls = new Hls({
        enableWorker: true,
        lowLatencyMode: false,
      });
      hlsRef.current = hls;

      hls.loadSource(src);
      hls.attachMedia(video);

      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        const lvls = hls.levels.map((l) => ({
          height: l.height,
          bitrate: l.bitrate,
        }));
        setLevels(lvls);
      });

      hls.on(Hls.Events.LEVEL_SWITCHED, (_, data) => {
        setCurrentLevel(data.level);
      });

      return () => {
        hls.destroy();
        hlsRef.current = null;
      };
    } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
      // Safari native HLS
      video.src = src;
    }
  }, [src]);

  const handleQualityChange = (level: number) => {
    if (hlsRef.current) {
      hlsRef.current.currentLevel = level;
    }
  };

  return (
    <div>
      <div className="player-wrapper">
        <video
          ref={videoRef}
          controls
          poster={poster}
          playsInline
          style={{ width: '100%', height: '100%' }}
        />
      </div>

      {/* Quality Selector */}
      {levels.length > 1 && (
        <div style={{
          display: 'flex',
          alignItems: 'center',
          gap: 8,
          marginTop: 12,
          flexWrap: 'wrap',
        }}>
          <span style={{ fontSize: 13, color: 'var(--color-text-tertiary)', fontWeight: 500 }}>
            Quality:
          </span>
          <button
            className={`btn btn-sm ${currentLevel === -1 ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => handleQualityChange(-1)}
          >
            Auto
          </button>
          {levels.map((lvl, i) => (
            <button
              key={i}
              className={`btn btn-sm ${currentLevel === i ? 'btn-primary' : 'btn-secondary'}`}
              onClick={() => handleQualityChange(i)}
            >
              {lvl.height}p
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
