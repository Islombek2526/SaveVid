// Offline nutqni matnga aylantirish (Whisper tiny, ONNX). Hamma narsa shu sahifaning o'z fayllaridan yuklanadi.
import './binfetch.js';
const here = new URL('./', import.meta.url).href;
self.installBinFetch(here);

let asr = null;
async function load() {
  if (!asr) {
    const { pipeline, env } = await import('./tf/transformers.min.js');
    env.allowRemoteModels = false;
    env.allowLocalModels = true;
    env.localModelPath = here + 'models/';
    env.backends.onnx.wasm.wasmPaths = here + 'tf/';
    env.backends.onnx.wasm.numThreads = 1;
    asr = await pipeline('automatic-speech-recognition', 'Xenova/whisper-tiny', {
      device: 'wasm',
      dtype: { encoder_model: 'q8', decoder_model_merged: 'q8' },
      progress_callback: p => self.postMessage({ type: 'load', p: { status: p.status, file: p.file, progress: p.progress } })
    });
  }
  return asr;
}

self.onmessage = async e => {
  const { id, audio, lang } = e.data;
  try {
    const run = await load();
    if (!audio) { self.postMessage({ type: 'done', id, out: null }); return; }
    const opts = { task: 'transcribe', return_timestamps: true };
    if (lang && lang !== 'auto') opts.language = lang;
    const out = await run(audio, opts);
    self.postMessage({ type: 'done', id, out: { text: out.text, chunks: (out.chunks || []).map(c => ({ text: c.text, timestamp: c.timestamp })) } });
  } catch (err) {
    self.postMessage({ type: 'err', id, msg: String((err && err.message) || err) });
  }
};
