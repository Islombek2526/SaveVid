// Model fayllari (.onnx, .tflite, .binarypb) sahifada base64 matn bo'laklari sifatida saqlanadi.
// Bu yordamchi fetch'ni o'rab, ularni asl ikkilik ko'rinishiga qaytarib beradi.
self.installBinFetch = function (base) {
  if (self.__binFetch) return;
  self.__binFetch = true;
  const orig = self.fetch.bind(self);
  let man = null;
  const b64 = s => { const bin = atob(s), u = new Uint8Array(bin.length); for (let i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i); return u; };
  self.fetch = async (input, init) => {
    const url = typeof input === 'string' ? input : (input && input.url) || String(input);
    if (!/\.(onnx|tflite|binarypb)(\?|#|$)/.test(url)) return orig(input, init);
    if (!man) man = await (await orig(new URL('bin.json', base).href)).json();
    const abs = new URL(url, self.location.href).pathname, at = abs.lastIndexOf('/ai/');
    const key = decodeURIComponent(at >= 0 ? abs.slice(at + 4) : abs.replace(/^\//, ''));
    const entry = man[key];
    if (!entry) return orig(input, init);
    const out = new Uint8Array(entry.size);
    let off = 0;
    for (const p of entry.parts) {
      const r = await orig(new URL(p, base).href);
      if (!r.ok) return new Response(null, { status: r.status, statusText: r.statusText });
      const u = b64((await r.text()).trim());
      out.set(u, off); off += u.length;
    }
    return new Response(out, { status: 200, headers: { 'Content-Type': 'application/octet-stream', 'Content-Length': String(out.length) } });
  };
};
