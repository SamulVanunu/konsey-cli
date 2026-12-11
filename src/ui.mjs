import readline from 'node:readline';
import { ansi } from './themes.mjs';

// @clack/prompts estetiğinde sıfır bağımlılıklı, hafif interaktif terminal bileşenleri

const SYM = {
  bar: '│',
  barStart: '┌',
  barEnd: '└',
  stepActive: '◆',
  stepDone: '◇',
  stepCancel: '■',
  radioOn: '●',
  radioOff: '○',
  checkOn: '◼',
  checkOff: '◻',
};

function makeAbortError() {
  const err = new Error('Kullanıcı tarafından iptal edildi');
  err.code = 'ABORT_ERR';
  return err;
}

export function createUI(painter) {
  const p = painter;

  function intro(title) {
    process.stdout.write(`${p.secondary(SYM.barStart)}  ${p.success('[OK]')} ${p.bold(p.primary(title))}\n`);
  }

  function outro(message) {
    process.stdout.write(`${p.muted(SYM.bar)}\n${p.secondary(SYM.barEnd)}  ${p.success('[OK]')} ${p.primary(message)}\n\n`);
  }

  function logInfo(message) {
    process.stdout.write(`${p.muted(SYM.bar)}  ${p.secondary('[BİLGİ]')} ${message}\n`);
  }

  function logSuccess(message) {
    process.stdout.write(`${p.muted(SYM.bar)}  ${p.success('[OK]')} ${message}\n`);
  }

  function logWarn(message) {
    process.stdout.write(`${p.muted(SYM.bar)}  ${p.warn('[UYARI]')} ${message}\n`);
  }

  function logError(message) {
    process.stdout.write(`${p.muted(SYM.bar)}  ${p.error('[HATA]')} ${message}\n`);
  }

  function note(title, lines) {
    const body = Array.isArray(lines) ? lines : String(lines).split('\n');
    process.stdout.write(`${p.muted(SYM.bar)}\n`);
    process.stdout.write(`${p.muted('├─')} ${p.bold(p.accent(title))}\n`);
    for (const line of body) {
      process.stdout.write(`${p.muted(SYM.bar)}  ${line}\n`);
    }
  }

  function spinner(initialText) {
    const frames = ['⠋', '⠙', '⠹', '⠸', '⠼', '⠴', '⠦', '⠧', '⠇', '⠏'];
    let idx = 0;
    let text = initialText;
    let timer = null;
    const isTTY = Boolean(process.stdout.isTTY);

    const render = () => {
      if (!isTTY) return;
      const frame = p.primary(frames[idx % frames.length]);
      idx++;
      process.stdout.write(`${ansi.clearLine}${frame}  ${text}`);
    };

    return {
      start(msg) {
        if (msg) text = msg;
        if (isTTY) {
          process.stdout.write(ansi.cursorHide);
          render();
          timer = setInterval(render, 80);
        } else {
          process.stdout.write(`${SYM.bar}  … ${text}\n`);
        }
      },
      message(msg) {
        text = msg;
      },
      stop(finalMsg, ok = true) {
        if (timer) clearInterval(timer);
        timer = null;
        if (isTTY) {
          process.stdout.write(ansi.clearLine + ansi.cursorShow);
        }
        const icon = ok ? p.success(SYM.stepDone) : p.error(SYM.stepCancel);
        process.stdout.write(`${icon}  ${finalMsg || text}\n`);
      },
    };
  }

  async function text({ message, placeholder = '', defaultValue = '', validate = null }) {
    if (!process.stdin.isTTY) {
      return defaultValue;
    }

    return new Promise((resolve, reject) => {
      const rl = readline.createInterface({
        input: process.stdin,
        output: process.stdout,
      });

      const hint = defaultValue
        ? p.muted(` (Enter = ${defaultValue.length > 48 ? defaultValue.slice(0, 45) + '...' : defaultValue})`)
        : placeholder
          ? p.muted(` (${placeholder})`)
          : '';

      process.stdout.write(`${p.muted(SYM.bar)}\n`);
      const promptStr = `${p.primary(SYM.stepActive)}  ${p.bold(message)}${hint}\n${p.muted(SYM.bar)}  ${p.secondary('›')} `;

      let cancelled = false;
      const onSigint = () => {
        cancelled = true;
        rl.close();
        process.stdout.write(`\n${p.error(SYM.stepCancel)}  ${p.muted('İptal edildi.')}\n`);
        reject(makeAbortError());
      };

      rl.once('SIGINT', onSigint);

      rl.question(promptStr, (answer) => {
        rl.removeListener('SIGINT', onSigint);
        rl.close();
        if (cancelled) return;

        const val = answer.trim() || defaultValue;
        if (validate) {
          const errMsg = validate(val);
          if (errMsg) {
            logWarn(p.warn(errMsg));
            text({ message, placeholder, defaultValue, validate }).then(resolve, reject);
            return;
          }
        }
        // Özet satırı
        process.stdout.write(
          `${ansi.up(2)}${ansi.clearLine}${p.success(SYM.stepDone)}  ${message}\n${ansi.clearLine}${p.muted(SYM.bar)}  ${p.muted(val || '—')}\n`
        );
        resolve(val);
      });
    });
  }

  async function confirm({ message, initialValue = true }) {
    const res = await select({
      message,
      initialIndex: initialValue ? 0 : 1,
      options: [
        { value: true, label: 'Evet' },
        { value: false, label: 'Hayır' },
      ],
    });
    return res;
  }

  async function select({ message, options, initialIndex = 0, maxVisible = 10 }) {
    if (!options.length) throw new Error('Seçenek listesi boş');
    if (!process.stdin.isTTY) return options[initialIndex]?.value ?? options[0].value;

    return new Promise((resolve, reject) => {
      let cursor = Math.max(0, Math.min(initialIndex, options.length - 1));
      let renderedLines = 0;

      readline.emitKeypressEvents(process.stdin);
      const wasRaw = process.stdin.isRaw;
      process.stdin.setRawMode(true);
      process.stdin.resume();
      process.stdout.write(ansi.cursorHide);

      const getWindow = () => {
        if (options.length <= maxVisible) return { start: 0, end: options.length };
        const half = Math.floor(maxVisible / 2);
        let start = Math.max(0, cursor - half);
        let end = start + maxVisible;
        if (end > options.length) {
          end = options.length;
          start = Math.max(0, end - maxVisible);
        }
        return { start, end };
      };

      const render = (first = false) => {
        if (!first && renderedLines > 0) {
          process.stdout.write(ansi.up(renderedLines));
        }

        const out = [];
        out.push(`${ansi.clearLine}${p.muted(SYM.bar)}`);
        out.push(
          `${ansi.clearLine}${p.primary(SYM.stepActive)}  ${p.bold(message)} ${p.muted('(↑/↓ veya j/k, Enter seç, Esc iptal)')}`
        );

        const { start, end } = getWindow();
        if (start > 0) {
          out.push(`${ansi.clearLine}${p.primary(SYM.bar)}  ${p.muted(`↑ ... (${start} üstte)`)}`);
        }

        for (let i = start; i < end; i++) {
          const opt = options[i];
          const active = i === cursor;
          const radio = active ? p.secondary(SYM.radioOn) : p.muted(SYM.radioOff);
          const label = active ? p.bold(opt.label) : p.muted(opt.label);
          const hint = opt.hint ? ` ${p.muted(`— ${opt.hint}`)}` : '';
          const numKey = i < 9 ? p.muted(`${i + 1}. `) : '   ';
          out.push(`${ansi.clearLine}${p.primary(SYM.bar)}  ${radio} ${numKey}${label}${hint}`);
        }

        if (end < options.length) {
          out.push(`${ansi.clearLine}${p.primary(SYM.bar)}  ${p.muted(`↓ ... (${options.length - end} altta)`)}`);
        }

        out.push(`${ansi.clearLine}${p.muted(SYM.barEnd)}`);
        renderedLines = out.length;
        process.stdout.write(out.join('\n') + '\n');
      };

      const cleanup = () => {
        process.stdin.removeListener('keypress', onKeypress);
        if (process.stdin.isTTY) process.stdin.setRawMode(Boolean(wasRaw));
        process.stdin.pause();
        process.stdout.write(ansi.cursorShow);
      };

      const clearBlock = () => {
        if (renderedLines > 0) {
          process.stdout.write(ansi.up(renderedLines));
          for (let i = 0; i < renderedLines; i++) {
            process.stdout.write(`${ansi.clearLine}\n`);
          }
          process.stdout.write(ansi.up(renderedLines));
        }
      };

      const finish = (chosen) => {
        cleanup();
        clearBlock();
        process.stdout.write(
          `${p.muted(SYM.bar)}\n${p.success(SYM.stepDone)}  ${message}\n${p.muted(SYM.bar)}  ${p.muted(chosen.label)}\n`
        );
        resolve(chosen.value);
      };

      const cancel = () => {
        cleanup();
        clearBlock();
        process.stdout.write(`${p.muted(SYM.bar)}\n${p.error(SYM.stepCancel)}  ${p.muted('İptal edildi.')}\n`);
        reject(makeAbortError());
      };

      const onKeypress = (str, key = {}) => {
        if ((key.ctrl && key.name === 'c') || key.name === 'escape' || str === 'q') {
          cancel();
          return;
        }
        if (key.name === 'up' || str === 'k') {
          cursor = (cursor - 1 + options.length) % options.length;
          render();
          return;
        }
        if (key.name === 'down' || str === 'j') {
          cursor = (cursor + 1) % options.length;
          render();
          return;
        }
        if (key.name === 'return' || key.name === 'enter') {
          finish(options[cursor]);
          return;
        }
        if (str && /^[1-9]$/.test(str)) {
          const idx = Number(str) - 1;
          if (idx < options.length) {
            cursor = idx;
            finish(options[cursor]);
          }
        }
      };

      process.stdin.on('keypress', onKeypress);
      render(true);
    });
  }

  async function multiselect({ message, options, initialValues = [], required = false, maxVisible = 10 }) {
    if (!options.length) return [];
    if (!process.stdin.isTTY) return initialValues;

    return new Promise((resolve, reject) => {
      let cursor = 0;
      const selected = new Set(initialValues);
      let renderedLines = 0;
      let warnText = '';

      readline.emitKeypressEvents(process.stdin);
      const wasRaw = process.stdin.isRaw;
      process.stdin.setRawMode(true);
      process.stdin.resume();
      process.stdout.write(ansi.cursorHide);

      const getWindow = () => {
        if (options.length <= maxVisible) return { start: 0, end: options.length };
        const half = Math.floor(maxVisible / 2);
        let start = Math.max(0, cursor - half);
        let end = start + maxVisible;
        if (end > options.length) {
          end = options.length;
          start = Math.max(0, end - maxVisible);
        }
        return { start, end };
      };

      const render = (first = false) => {
        if (!first && renderedLines > 0) {
          process.stdout.write(ansi.up(renderedLines));
        }

        const out = [];
        out.push(`${ansi.clearLine}${p.muted(SYM.bar)}`);
        out.push(
          `${ansi.clearLine}${p.primary(SYM.stepActive)}  ${p.bold(message)} ${p.muted('(Boşluk: seç, a: tümü, Enter: onayla)')}`
        );

        const { start, end } = getWindow();
        if (start > 0) {
          out.push(`${ansi.clearLine}${p.primary(SYM.bar)}  ${p.muted(`↑ ... (${start} üstte)`)}`);
        }

        for (let i = start; i < end; i++) {
          const opt = options[i];
          const active = i === cursor;
          const isChecked = selected.has(opt.value);
          const box = isChecked ? p.success(SYM.checkOn) : active ? p.secondary(SYM.checkOff) : p.muted(SYM.checkOff);
          const label = active ? p.bold(opt.label) : isChecked ? opt.label : p.muted(opt.label);
          const hint = opt.hint ? ` ${p.muted(`(${opt.hint})`)}` : '';
          out.push(`${ansi.clearLine}${p.primary(SYM.bar)}  ${box} ${label}${hint}`);
        }

        if (end < options.length) {
          out.push(`${ansi.clearLine}${p.primary(SYM.bar)}  ${p.muted(`↓ ... (${options.length - end} altta)`)}`);
        }

        if (warnText) {
          out.push(`${ansi.clearLine}${p.primary(SYM.bar)}  ${p.warn(warnText)}`);
        }

        out.push(`${ansi.clearLine}${p.muted(SYM.barEnd)}  ${p.muted(`Seçili: ${selected.size}/${options.length}`)}`);
        renderedLines = out.length;
        process.stdout.write(out.join('\n') + '\n');
      };

      const cleanup = () => {
        process.stdin.removeListener('keypress', onKeypress);
        if (process.stdin.isTTY) process.stdin.setRawMode(Boolean(wasRaw));
        process.stdin.pause();
        process.stdout.write(ansi.cursorShow);
      };

      const clearBlock = () => {
        if (renderedLines > 0) {
          process.stdout.write(ansi.up(renderedLines));
          for (let i = 0; i < renderedLines; i++) {
            process.stdout.write(`${ansi.clearLine}\n`);
          }
          process.stdout.write(ansi.up(renderedLines));
        }
      };

      const onKeypress = (str, key = {}) => {
        warnText = '';
        if ((key.ctrl && key.name === 'c') || key.name === 'escape') {
          cleanup();
          clearBlock();
          process.stdout.write(`${p.muted(SYM.bar)}\n${p.error(SYM.stepCancel)}  ${p.muted('İptal edildi.')}\n`);
          reject(makeAbortError());
          return;
        }
        if (key.name === 'up' || str === 'k') {
          cursor = (cursor - 1 + options.length) % options.length;
          render();
          return;
        }
        if (key.name === 'down' || str === 'j') {
          cursor = (cursor + 1) % options.length;
          render();
          return;
        }
        if (key.name === 'space') {
          const val = options[cursor].value;
          if (selected.has(val)) selected.delete(val);
          else selected.add(val);
          render();
          return;
        }
        if (str === 'a' || str === 'A') {
          if (selected.size === options.length) {
            selected.clear();
          } else {
            for (const o of options) selected.add(o.value);
          }
          render();
          return;
        }
        if (key.name === 'return' || key.name === 'enter') {
          if (required && selected.size === 0) {
            warnText = 'En az bir öğe seçmelisiniz (Boşluk tuşu ile işaretleyin).';
            render();
            return;
          }
          const orderedValues = options.filter((o) => selected.has(o.value)).map((o) => o.value);
          const summaryLabels = options
            .filter((o) => selected.has(o.value))
            .map((o) => o.label)
            .slice(0, 3);
          const summary =
            orderedValues.length === 0
              ? 'Hiçbiri'
              : orderedValues.length <= 3
                ? summaryLabels.join(', ')
                : `${summaryLabels.join(', ')} (+${orderedValues.length - 3} daha)`;

          cleanup();
          clearBlock();
          process.stdout.write(
            `${p.muted(SYM.bar)}\n${p.success(SYM.stepDone)}  ${message}\n${p.muted(SYM.bar)}  ${p.muted(summary)}\n`
          );
          resolve(orderedValues);
        }
      };

      process.stdin.on('keypress', onKeypress);
      render(true);
    });
  }

  function renderProgressBar({ percent = 0, speed = '', eta = '', size = '', label = 'İndiriliyor' }) {
    if (!process.stdout.isTTY) return;
    const width = 22;
    const clamped = Math.max(0, Math.min(100, percent));
    const filled = Math.round((clamped / 100) * width);
    // Tasarım paftasındaki 4. Panel stili: İndiriliyor: [███████████░░░░░░] 68.4% | 14.2 MB/s | Kalan: 00:18
    const barInner = p.primary('█'.repeat(filled)) + p.muted('░'.repeat(width - filled));
    const bar = `${p.secondary('[')}${barInner}${p.secondary(']')}`;
    const pctStr = p.bold(`${clamped.toFixed(1).padStart(5, ' ')}%`);
    const parts = [pctStr];
    if (speed) parts.push(p.primary(speed));
    else if (size) parts.push(p.muted(size));
    if (eta) parts.push(p.muted(`Kalan: ${eta}`));
    const metrics = parts.join(p.muted(' | '));
    const prefix = label && label !== 'İndiriliyor' ? `İndiriliyor (${p.secondary(label)})` : 'İndiriliyor';
    process.stdout.write(`${ansi.clearLine}${p.muted(SYM.bar)}  ${prefix}: ${bar} ${metrics}`);
  }

  return {
    intro,
    outro,
    logInfo,
    logSuccess,
    logWarn,
    logError,
    note,
    spinner,
    text,
    confirm,
    select,
    multiselect,
    renderProgressBar,
  };
}
