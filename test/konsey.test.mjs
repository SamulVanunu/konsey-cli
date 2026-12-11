import test from 'node:test';
import assert from 'node:assert/strict';
import {
  parseTimestampToSeconds,
  parseClipRange,
  buildDownloadArgs,
  formatDuration,
  formatBytes,
} from '../src/ytdlp.mjs';
import { extractUrlsFromText, isLikelyUrl } from '../src/clipboard.mjs';
import { DEFAULT_CONFIG, resolveOutputTemplate } from '../src/config.mjs';
import { parseCliArgs } from '../src/index.mjs';

test('Zaman aralığı ve kesit (clip) ayrıştırma', () => {
  assert.equal(parseTimestampToSeconds('01:20'), 80);
  assert.equal(parseTimestampToSeconds('01:02:03'), 3723);
  assert.equal(parseTimestampToSeconds('end'), Infinity);

  const ok = parseClipRange('01:20-02:45');
  assert.equal(ok.sectionArg, '*01:20-02:45');
  assert.equal(ok.startSec, 80);
  assert.equal(ok.endSec, 165);

  const toEnd = parseClipRange('00:30 - son');
  assert.equal(toEnd.sectionArg, '*00:30-inf');

  const invalidOrder = parseClipRange('03:00-01:00');
  assert.ok(invalidOrder.error);

  const badFmt = parseClipRange('abc-def');
  assert.ok(badFmt.error);
});

test('URL doğrulama ve toplu metin ayrıştırma', () => {
  assert.equal(isLikelyUrl('https://youtu.be/dQw4w9WgXcQ'), true);
  assert.equal(isLikelyUrl('not-a-url'), false);

  const extracted = extractUrlsFromText(`
    # Yorum satırı
    https://www.youtube.com/watch?v=111
    https://x.com/test/status/222 https://youtu.be/111
    https://www.youtube.com/watch?v=111
  `);
  assert.deepEqual(extracted, [
    'https://www.youtube.com/watch?v=111',
    'https://x.com/test/status/222',
    'https://youtu.be/111',
  ]);
});

test('CLI argümanları ve yt-dlp komut üretimi (çerez, altyazı, kesit, şablon)', () => {
  const flags = parseCliArgs([
    'https://youtu.be/abc123',
    '-q',
    '1080p',
    '--clip',
    '00:15-00:45',
    '--cookies',
    'firefox',
    '--subs',
    'tr,en',
    '--thumb',
    '-t',
    'channel_folder',
  ]);

  assert.equal(flags.urls[0], 'https://youtu.be/abc123');
  assert.equal(flags.qualityHeight, 1080);
  assert.equal(flags.clip, '00:15-00:45');
  assert.equal(flags.cookiesBrowser, 'firefox');
  assert.equal(flags.subs, true);
  assert.equal(flags.subLangs, 'tr,en');
  assert.equal(flags.thumbnail, true);
  assert.equal(flags.templateId, 'channel_folder');

  const clipInfo = parseClipRange(flags.clip);
  const { args } = buildDownloadArgs({
    url: flags.urls[0],
    config: { ...DEFAULT_CONFIG, downloadDir: '/tmp/yoinkx-test-dl' },
    qualityChoice: {
      mode: 'video',
      height: 1080,
      formatSelector: 'bestvideo+bestaudio/best',
      label: '1080p',
    },
    outputDir: '/tmp/yoinkx-test-dl',
    templateId: flags.templateId,
    clipInfo,
    extras: {
      cookiesFromBrowser: flags.cookiesBrowser,
      downloadSubs: flags.subs,
      subLangs: flags.subLangs,
      saveThumbnail: flags.thumbnail,
    },
  });

  assert.ok(args.includes('--cookies-from-browser'));
  assert.ok(args.includes('firefox'));
  assert.ok(args.includes('--js-runtimes'));
  assert.ok(args.includes('--remote-components'));
  assert.ok(args.includes('-S'));
  assert.ok(args.includes('res:1080'));
  assert.ok(args.includes('--download-sections'));
  assert.ok(args.includes('*00:15-00:45'));
  assert.equal(args.includes('--force-keyframes-at-cuts'), false);
  assert.ok(args.includes('--write-subs'));
  assert.ok(args.includes('--ignore-errors'));
  assert.ok(args.includes('--write-thumbnail'));
  assert.equal(resolveOutputTemplate(DEFAULT_CONFIG, 'channel_folder'), '%(uploader,channel|Unknown)s/%(title)s.%(ext)s');
  assert.equal(formatDuration(125), '02:05');
  assert.equal(formatBytes(10485760), '~10.0 MB');

  const plFlags = parseCliArgs(['download', 'https://youtube.com/playlist?list=123', '--items', '1,3', '--update']);
  assert.equal(plFlags.urls[0], 'https://youtube.com/playlist?list=123');
  assert.equal(plFlags.playlistItems, '1,3');
  assert.equal(plFlags.updateYtdlp, true);
  assert.equal(DEFAULT_CONFIG.theme, 'konsey');
});
