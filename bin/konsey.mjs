#!/usr/bin/env node
import { main } from '../src/index.mjs';

main(process.argv.slice(2)).catch((err) => {
  if (err && err.code === 'ABORT_ERR') {
    process.exit(0);
  }
  console.error('\n\x1b[38;2;210;35;35m[HATA] Operasyon kesintiye uğradı:\x1b[0m', err?.message || err);
  process.exit(1);
});
