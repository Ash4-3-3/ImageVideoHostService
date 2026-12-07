import type { Metadata } from 'next';
import './globals.css';
import { Providers } from './providers';

export const metadata: Metadata = {
  title: 'StreamHost — Image & Video Hosting Platform',
  description: 'SaaS platform for hosting, transcoding, and delivering images and videos with HLS adaptive streaming, CDN delivery, and on-the-fly image transformations.',
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en">
      <body>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
