package com.example.render

/**
 * Generates a self-contained, offline-capable HTML5 sandbox document supporting:
 * - Three.js-style 3D projection helpers (THREE3D.drawGrid, drawCube, drawRing)
 * - Remotion helpers (interpolate, spring, Easing, drawTitleCard, drawSubtitle)
 * - Hypframe helpers (hypframe keyframe evaluator, hypGlow)
 * - 2.5D Stickman helpers (stickman.drawValley, drawCharacter, drawCar, drawTrain, drawSparks, drawExplosion)
 *
 * Exposes window.__renderFrame(frame, totalFrames, fps) for deterministic preview & MP4 frame capture.
 */
object AnimationRuntimeHtml {

    fun isFullHtml(userCode: String): Boolean {
        val head = userCode.trimStart().take(120).lowercase()
        return head.startsWith("<!doctype") ||
            head.startsWith("<html") ||
            head.startsWith("<head") ||
            head.startsWith("<body") ||
            head.startsWith("<script") ||
            head.startsWith("<canvas") ||
            head.startsWith("<div")
    }

    fun buildHtml(userCode: String, width: Int, height: Int): String {
        if (isFullHtml(userCode)) {
            return injectHtmlBridge(userCode)
        }
        val safeCode = userCode.replace("</script>", "<\\/script>")
        return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
<style>
  html, body { margin: 0; padding: 0; background: #070A10; overflow: hidden; width: 100%; height: 100%; }
  canvas { display: block; width: 100%; height: 100%; object-fit: contain; }
</style>
</head>
<body>
<canvas id="stage" width="$width" height="$height"></canvas>
<script>
const canvas = document.getElementById('stage');
const ctx = canvas.getContext('2d');
const width = $width;
const height = $height;

// --- Remotion-compatible math helpers ---
function interpolate(val, inputRange, outputRange, opts) {
  const [inMin, inMax] = inputRange;
  const [outMin, outMax] = outputRange;
  let t = (val - inMin) / ((inMax - inMin) || 1);
  if (!opts || opts.clamp !== false) t = Math.max(0, Math.min(1, t));
  return outMin + t * (outMax - outMin);
}

function spring({ frame, fps, config }) {
  const damping = (config && config.damping) || 14;
  const stiffness = (config && config.stiffness) || 100;
  const t = Math.max(0, frame) / (fps || 60);
  const w0 = Math.sqrt(stiffness);
  const zeta = damping / (2 * w0);
  if (zeta < 1) {
    const wd = w0 * Math.sqrt(1 - zeta * zeta);
    return Math.max(0, 1 - Math.exp(-zeta * w0 * t) * (Math.cos(wd * t) + (zeta * w0 / wd) * Math.sin(wd * t)));
  }
  return Math.max(0, 1 - Math.exp(-w0 * t) * (1 + w0 * t));
}

const Easing = {
  inOut: t => t < 0.5 ? 2*t*t : -1+(4-2*t)*t,
  outCubic: t => 1 - Math.pow(1 - t, 3),
  inOutCubic: t => t < 0.5 ? 4*t*t*t : 1 - Math.pow(-2*t + 2, 3) / 2
};

// --- Hypframe keyframe evaluator ---
function hypframe(keyframes, p) {
  if (!keyframes || keyframes.length === 0) return {};
  if (p <= keyframes[0].at) return Object.assign({}, keyframes[0]);
  const last = keyframes[keyframes.length - 1];
  if (p >= last.at) return Object.assign({}, last);
  for (let i = 0; i < keyframes.length - 1; i++) {
    const a = keyframes[i], b = keyframes[i + 1];
    if (p >= a.at && p <= b.at) {
      const t = Easing.inOut((p - a.at) / ((b.at - a.at) || 1));
      const out = {};
      Object.keys(a).forEach(k => {
        if (k === 'at') return;
        out[k] = typeof a[k] === 'number' && typeof b[k] === 'number' ? a[k] + (b[k] - a[k]) * t : a[k];
      });
      return out;
    }
  }
  return Object.assign({}, last);
}

function hypGlow(c, x, y, r, color, alpha) {
  c.save();
  const g = c.createRadialGradient(x, y, 0, x, y, Math.max(1, r));
  g.addColorStop(0, color);
  g.addColorStop(1, 'rgba(0,0,0,0)');
  c.globalAlpha = alpha == null ? 0.5 : alpha;
  c.fillStyle = g;
  c.beginPath();
  c.arc(x, y, Math.max(1, r), 0, Math.PI * 2);
  c.fill();
  c.restore();
}

// --- Shared motion typography & subtitles ---
function drawTitleCard(c, title, sub, cx, cy, accent, alpha, scale) {
  c.save();
  c.globalAlpha = Math.max(0, Math.min(1, alpha == null ? 1 : alpha));
  c.translate(cx, cy);
  c.scale(scale || 1, scale || 1);
  const bw = Math.min(width * 0.84, 560);
  const bh = Math.max(64, Math.min(width, height) * 0.13);
  c.fillStyle = 'rgba(11,14,20,0.86)';
  c.strokeStyle = accent || '#00E5FF';
  c.lineWidth = 3;
  roundRect(c, -bw/2, -bh/2, bw, bh, 14);
  c.fill(); c.stroke();
  c.textAlign = 'center';
  c.fillStyle = accent || '#00E5FF';
  c.font = 'bold ' + Math.round(bh * 0.42) + 'px sans-serif';
  c.fillText(title, 0, -bh * 0.04);
  if (sub) {
    c.fillStyle = '#E2E8F0';
    c.font = 'bold ' + Math.round(bh * 0.21) + 'px monospace';
    c.fillText(sub, 0, bh * 0.28);
  }
  c.restore();
}

function drawSubtitle(c, text, p, w, h) {
  const words = String(text || '').trim().split(/\s+/).filter(Boolean);
  if (!words.length) return;
  const chunks = [];
  for (let i = 0; i < words.length; i += 4) chunks.push(words.slice(i, i + 4).join(' '));
  const idx = Math.max(0, Math.min(chunks.length - 1, Math.floor((p || 0) * chunks.length)));
  const line = chunks[idx];
  const fs = Math.max(24, Math.min(54, Math.min(w, h) * 0.068));
  c.save();
  c.font = '900 ' + Math.round(fs) + 'px sans-serif';
  c.textAlign = 'center';
  c.lineJoin = 'round';
  c.lineWidth = Math.max(5, fs * 0.22);
  c.strokeStyle = '#000000';
  c.strokeText(line, w / 2, h * 0.88);
  c.fillStyle = '#FFFFFF';
  c.fillText(line, w / 2, h * 0.88);
  c.restore();
}

function roundRect(c, x, y, w, h, r) {
  c.beginPath();
  c.moveTo(x+r, y); c.arcTo(x+w, y, x+w, y+h, r); c.arcTo(x+w, y+h, x, y+h, r);
  c.arcTo(x, y+h, x, y, r); c.arcTo(x, y, x+w, y, r); c.closePath();
}

// --- Lightweight offline Three.js-compatible 3D projection engine ---
const THREE3D = {
  project(x, y, z, cx, cy, fov) {
    const d = fov / (fov + z + 3.8);
    return { x: cx + x * d, y: cy + y * d, d };
  },
  rot(p, rx, ry) {
    let { x, y, z } = p;
    const cy1 = Math.cos(ry), sy1 = Math.sin(ry);
    const x1 = x * cy1 - z * sy1, z1 = x * sy1 + z * cy1;
    const cx1 = Math.cos(rx), sx1 = Math.sin(rx);
    const y2 = y * cx1 - z1 * sx1, z2 = y * sx1 + z1 * cx1;
    return { x: x1, y: y2, z: z2 };
  },
  drawGrid(c, w, h, shift, color) {
    c.save();
    c.strokeStyle = color || '#00E5FF';
    c.globalAlpha = 0.22;
    c.lineWidth = 1.5;
    const horizon = h * 0.52;
    for (let i = 0; i <= 10; i++) {
      const t = ((i / 10) + (shift % 1)) % 1;
      const y = horizon + (h - horizon) * (t * t);
      c.beginPath(); c.moveTo(0, y); c.lineTo(w, y); c.stroke();
    }
    for (let i = -6; i <= 6; i++) {
      c.beginPath(); c.moveTo(w/2 + i * w * 0.03, horizon); c.lineTo(w/2 + i * w * 0.22, h); c.stroke();
    }
    c.restore();
  },
  drawCube(c, cx, cy, size, rx, ry, stroke, fill) {
    const verts = [
      [-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],
      [-1,-1, 1],[1,-1, 1],[1,1, 1],[-1,1, 1]
    ].map(v => this.rot({ x: v[0], y: v[1], z: v[2] }, rx, ry));
    const p2 = verts.map(v => this.project(v.x * size, v.y * size, v.z, cx, cy, 4.2));
    const faces = [
      [0,1,2,3],[4,5,6,7],[0,1,5,4],[2,3,7,6],[0,3,7,4],[1,2,6,5]
    ].map(f => ({ f, z: f.reduce((s, i) => s + verts[i].z, 0) / 4 }))
     .sort((a, b) => b.z - a.z);
    c.save();
    faces.forEach((face, idx) => {
      c.beginPath();
      face.f.forEach((vi, j) => {
        if (j === 0) c.moveTo(p2[vi].x, p2[vi].y);
        else c.lineTo(p2[vi].x, p2[vi].y);
      });
      c.closePath();
      c.fillStyle = fill || '#0D2233';
      c.globalAlpha = 0.45 + idx * 0.09;
      c.fill();
      c.globalAlpha = 1;
      c.strokeStyle = stroke || '#00E5FF';
      c.lineWidth = 3;
      c.stroke();
    });
    c.restore();
  },
  drawRing(c, cx, cy, radius, rx, ry, color) {
    c.save();
    c.strokeStyle = color || '#FFB300';
    c.lineWidth = 3;
    c.beginPath();
    const segs = 48;
    for (let i = 0; i <= segs; i++) {
      const a = (i / segs) * Math.PI * 2;
      const v = this.rot({ x: Math.cos(a), y: Math.sin(a), z: 0 }, rx, ry);
      const p = this.project(v.x * radius, v.y * radius, v.z, cx, cy, 4.2);
      if (i === 0) c.moveTo(p.x, p.y); else c.lineTo(p.x, p.y);
    }
    c.stroke();
    c.restore();
  }
};

// --- 2.5D Stickman Storytelling Helpers ---
const stickman = {
  drawValley(c, w, h, t) {
    const sky = c.createLinearGradient(0, 0, 0, h * 0.6);
    sky.addColorStop(0, '#2A4C9E'); sky.addColorStop(1, '#7CA8E6');
    c.fillStyle = sky; c.fillRect(0, 0, w, h);
    // Peaks
    c.beginPath();
    c.moveTo(0, h*0.56); c.lineTo(w*0.18, h*0.24); c.lineTo(w*0.36, h*0.38);
    c.lineTo(w*0.54, h*0.19); c.lineTo(w*0.76, h*0.34); c.lineTo(w, h*0.23); c.lineTo(w, h*0.6); c.closePath();
    const pk = c.createLinearGradient(0, h*0.19, 0, h*0.56);
    pk.addColorStop(0, '#F1F5F9'); pk.addColorStop(1, '#7D8FB3');
    c.fillStyle = pk; c.fill(); c.strokeStyle = '#182032'; c.lineWidth = 3; c.stroke();
    // Forest hill
    c.beginPath();
    c.moveTo(0, h*0.62); c.quadraticCurveTo(w*0.3, h*0.40, w*0.58, h*0.50);
    c.quadraticCurveTo(w*0.82, h*0.40, w, h*0.58); c.lineTo(w, h); c.lineTo(0, h); c.closePath();
    c.fillStyle = '#33533B'; c.fill(); c.stroke();
    // Tunnel 1904
    const tcx = w*0.62, tby = h*0.54, tw = w*0.28, th = h*0.17;
    c.fillStyle = '#9AA3B0'; roundRect(c, tcx-tw/2, tby-th, tw, th, 10); c.fill(); c.stroke();
    c.fillStyle = '#0B0E14'; c.beginPath();
    c.arc(tcx, tby - th*0.45, tw*0.28, Math.PI, 0);
    c.lineTo(tcx+tw*0.28, tby); c.lineTo(tcx-tw*0.28, tby); c.closePath(); c.fill();
    c.fillStyle = '#1E293B'; c.font = 'bold ' + Math.round(tw*0.12) + 'px serif'; c.textAlign = 'center';
    c.fillText('1904', tcx, tby - th*0.82);
    // Pine trees
    [0.08, 0.19, 0.32, 0.44, 0.78, 0.90].forEach((fx, i) => {
      const tx = fx*w, ty = h*(0.52 + (i%2)*0.04), ph = h*0.13;
      for (let tier=0; tier<3; tier++) {
        c.fillStyle = ['#244A34','#2E5E42','#397352'][tier];
        c.beginPath();
        c.moveTo(tx, ty - ph*(0.5 + tier*0.22));
        c.lineTo(tx - ph*(0.38 - tier*0.07), ty - ph*(0.16 + tier*0.20));
        c.lineTo(tx + ph*(0.38 - tier*0.07), ty - ph*(0.16 + tier*0.20));
        c.closePath(); c.fill(); c.stroke();
      }
    });
    // River + trestle bridge
    const rg = c.createLinearGradient(0, h*0.78, 0, h);
    rg.addColorStop(0, '#1D5CA8'); rg.addColorStop(1, '#0C2D57');
    c.fillStyle = rg; c.fillRect(0, h*0.78, w, h*0.22);
    c.fillStyle = '#7A5635'; c.fillRect(0, h*0.65, w, h*0.14);
    const off = (t * 28) % 44;
    for (let x = -44 - off; x < w + 44; x += 44) {
      c.fillStyle = '#4E342E'; c.fillRect(x, h*0.68, 18, h*0.09); c.strokeRect(x, h*0.68, 18, h*0.09);
    }
    c.strokeStyle = '#CFD8DC'; c.lineWidth = Math.max(4, h*0.008);
    c.beginPath(); c.moveTo(0, h*0.70); c.lineTo(w, h*0.70); c.moveTo(0, h*0.75); c.lineTo(w, h*0.75); c.stroke();
  },
  drawCharacter(c, cx, cy, s, t, opts) {
    const role = (opts && opts.role) || 'OUTLAW';
    const pose = (opts && opts.pose) || 'IDLE';
    const expr = (opts && opts.expr) || 'HAPPY';
    const bob = pose === 'LAUGH' ? Math.abs(Math.sin(t*10))*s*0.09 : pose === 'JUMP' ? Math.abs(Math.sin(t*5))*s*0.42 : Math.sin(t*3)*s*0.03;
    const ink = Math.max(2.6, s * 0.08);
    c.save(); c.translate(cx, cy - bob); c.lineCap = 'round'; c.lineJoin = 'round'; c.strokeStyle = '#111318';
    // Legs
    c.lineWidth = ink * 1.1;
    c.beginPath(); c.moveTo(-s*0.1, -s*0.45); c.lineTo(-s*0.16, 0); c.moveTo(s*0.1, -s*0.45); c.lineTo(s*0.16, 0); c.stroke();
    // Torso
    c.fillStyle = role === 'SHERIFF' ? '#A15A2A' : role === 'POLICE' ? '#1E4E8C' : '#E53935';
    roundRect(c, -s*0.26, -s*1.08, s*0.52, s*0.64, s*0.14); c.fill();
    if (role === 'OUTLAW') {
      c.fillStyle = '#FFFFFF';
      c.fillRect(-s*0.24, -s*0.92, s*0.48, s*0.12); c.fillRect(-s*0.24, -s*0.68, s*0.48, s*0.12);
    }
    c.lineWidth = ink; c.stroke();
    // Arms
    const swing = Math.sin(t * (pose === 'WRENCH' ? 9 : 6)) * s * 0.2;
    c.beginPath(); c.moveTo(-s*0.24, -s*0.9); c.lineTo(-s*0.52, -s*0.72 + swing);
    c.moveTo(s*0.24, -s*0.9); c.lineTo(s*0.54, pose === 'WAVE' ? -s*1.25 + swing*0.5 : -s*0.7 - swing);
    c.stroke();
    // Head
    const hy = -s * 1.44, hr = s * 0.35;
    c.fillStyle = '#FFF8F2'; c.beginPath(); c.arc(0, hy, hr, 0, Math.PI*2); c.fill(); c.stroke();
    // Eyes
    c.fillStyle = '#111318';
    if (expr === 'LAUGH') {
      c.beginPath(); c.arc(-hr*0.32, hy - hr*0.08, hr*0.14, Math.PI, 0); c.stroke();
      c.beginPath(); c.arc(hr*0.32, hy - hr*0.08, hr*0.14, Math.PI, 0); c.stroke();
    } else {
      c.beginPath(); c.arc(-hr*0.32, hy - hr*0.12, hr*0.1, 0, Math.PI*2); c.arc(hr*0.32, hy - hr*0.12, hr*0.1, 0, Math.PI*2); c.fill();
    }
    // Hat
    if (role === 'SHERIFF') {
      c.fillStyle = '#E6D2B5'; c.beginPath(); c.ellipse(0, hy - hr*0.62, hr*1.45, hr*0.26, 0, 0, Math.PI*2); c.fill(); c.stroke();
      roundRect(c, -hr*0.78, hy - hr*1.28, hr*1.56, hr*0.68, hr*0.25); c.fill(); c.stroke();
    } else {
      c.fillStyle = '#C89B3C'; roundRect(c, -hr*0.95, hy - hr*1.12, hr*1.9, hr*0.52, hr*0.22); c.fill(); c.stroke();
    }
    c.restore();
  },
  drawCar(c, cx, cy, s, t, isSheriff) {
    const ink = Math.max(2.6, s * 0.06);
    c.save(); c.translate(cx, cy - Math.abs(Math.sin(t*14))*s*0.04); c.strokeStyle = '#111318'; c.lineWidth = ink;
    if (!isSheriff) {
      c.fillStyle = '#9E5A28'; roundRect(c, -s*1.15, -s*1.38, s*1.15, s*0.96, 8); c.fill(); c.stroke();
    }
    c.fillStyle = isSheriff ? '#263238' : '#F5C132';
    roundRect(c, -s*1.2, -s*0.76, s*2.32, s*0.48, 10); c.fill(); c.stroke();
    if (isSheriff && Math.sin(t*16) > 0) { hypGlow(c, s*0.1, -s*1.1, s*0.55, '#FF1744', 0.8); }
    [-s*0.7, s*0.7].forEach(wx => {
      c.fillStyle = '#1E242B'; c.beginPath(); c.arc(wx, -s*0.22, s*0.28, 0, Math.PI*2); c.fill(); c.stroke();
      c.fillStyle = '#CFD8DC'; c.beginPath(); c.arc(wx, -s*0.22, s*0.16, 0, Math.PI*2); c.fill();
    });
    c.restore();
  },
  drawTrain(c, cx, cy, s, t) {
    const ink = Math.max(2.6, s * 0.06);
    c.save(); c.translate(cx, cy); c.strokeStyle = '#111318'; c.lineWidth = ink;
    for (let i=0;i<3;i++) {
      const p = ((t*1.2 + i*0.33)%1);
      c.fillStyle = 'rgba(220,228,238,' + (1-p)*0.7 + ')';
      c.beginPath(); c.arc(s*0.6 + p*s*1.2, -s*1.65 - p*s*0.6, s*(0.2+p*0.25), 0, Math.PI*2); c.fill();
    }
    c.fillStyle = '#1F2937'; roundRect(c, -s*1.2, -s*1.2, s*2.3, s*0.86, 16); c.fill(); c.stroke();
    c.fillStyle = '#FFF59D'; c.beginPath(); c.arc(-s*1.18, -s*0.8, s*0.18, 0, Math.PI*2); c.fill(); c.stroke();
    c.fillStyle = '#D32F2F'; c.beginPath(); c.moveTo(-s*1.1, -s*0.42); c.lineTo(-s*1.62, -s*0.08); c.lineTo(-s*1.1, -s*0.08); c.closePath(); c.fill(); c.stroke();
    c.restore();
  },
  drawSparks(c, cx, cy, s, t) {
    c.save(); c.lineWidth = Math.max(2.5, s*0.06); c.lineCap = 'round';
    for (let i=0; i<14; i++) {
      const p = (t*2.6 + i*0.19) % 1;
      const a = -2.8 + (i%7)*0.28;
      const d = s*(0.2 + p*1.3);
      c.strokeStyle = i%2===0 ? '#FFF59D' : '#FF9800'; c.globalAlpha = 1-p;
      c.beginPath(); c.moveTo(cx+Math.cos(a)*d, cy+Math.sin(a)*d);
      c.lineTo(cx+Math.cos(a)*(d+s*0.26), cy+Math.sin(a)*(d+s*0.26)); c.stroke();
    }
    c.restore();
  },
  drawExplosion(c, cx, cy, s, t) {
    const p = 0.85 + Math.abs(Math.sin(t*7))*0.28;
    hypGlow(c, cx, cy, s*1.4*p, '#FF6F00', 0.95);
    hypGlow(c, cx, cy, s*0.8*p, '#FFF59D', 0.95);
  }
};

// --- Compiled user animation function ---
const __rawCode = ${quoteJsString(safeCode)};
const __isEmptyCode = !__rawCode || !__rawCode.trim();
let __userFn = null;
let __compileErr = null;
if (!__isEmptyCode) {
  try {
    __userFn = new Function('ctx','frame','fps','durationInFrames','progress','time','width','height','interpolate','spring','Easing','hypframe','hypGlow','drawTitleCard','drawSubtitle','THREE3D','stickman', __rawCode);
  } catch (err) {
    __compileErr = err && err.message ? err.message : String(err);
  }
}

window.__renderFrame = function(frame, durationInFrames, fps) {
  const safeDur = Math.max(1, durationInFrames || 180);
  const safeFps = Math.max(1, fps || 60);
  const progress = Math.max(0, Math.min(1, frame / safeDur));
  const time = frame / safeFps;
  if (__isEmptyCode) {
    ctx.fillStyle = '#070A10'; ctx.fillRect(0, 0, width, height);
    ctx.strokeStyle = 'rgba(0,229,255,0.18)'; ctx.lineWidth = 2;
    ctx.strokeRect(24, 24, width - 48, height - 48);
    ctx.fillStyle = '#00E5FF'; ctx.font = 'bold ' + Math.round(Math.min(width, height) * 0.045) + 'px monospace';
    ctx.textAlign = 'center';
    ctx.fillText('ZEROFRAME CODE CANVAS', width/2, height*0.47);
    ctx.fillStyle = '#94A3B8'; ctx.font = Math.round(Math.min(width, height) * 0.03) + 'px sans-serif';
    ctx.fillText('Tulis kode animasi lalu tekan Run Preview', width/2, height*0.54);
    return;
  }
  if (__compileErr) {
    ctx.fillStyle = '#1D0C0E'; ctx.fillRect(0, 0, width, height);
    ctx.fillStyle = '#FF5252'; ctx.font = 'bold 28px monospace'; ctx.textAlign = 'center';
    ctx.fillText('JS SYNTAX ERROR', width/2, height*0.44);
    ctx.fillStyle = '#FFD5D5'; ctx.font = '20px monospace';
    ctx.fillText(__compileErr.slice(0, 56), width/2, height*0.52);
    return;
  }
  try {
    __userFn(ctx, frame, safeFps, safeDur, progress, time, width, height,
      interpolate, spring, Easing, hypframe, hypGlow, drawTitleCard, drawSubtitle, THREE3D, stickman);
  } catch (err) {
    ctx.fillStyle = 'rgba(29,12,14,0.85)'; ctx.fillRect(0, 0, width, height);
    ctx.fillStyle = '#FF5252'; ctx.font = 'bold 26px monospace'; ctx.textAlign = 'center';
    ctx.fillText('RUNTIME ERROR', width/2, height*0.45);
    ctx.fillStyle = '#FFD5D5'; ctx.font = '18px monospace';
    ctx.fillText(String(err.message || err).slice(0, 58), width/2, height*0.52);
  }
};

window.__capturePng = function(frame, durationInFrames, fps) {
  window.__renderFrame(frame, durationInFrames, fps);
  return canvas.toDataURL('image/png');
};

// Initial frame preview
window.__renderFrame(0, 300, 60);
</script>
</body>
</html>
"""
    }

    private fun injectHtmlBridge(rawHtml: String): String {
        val bridge = """
<script>
(function(){
  const __origNow = performance.now.bind(performance);
  const __pageOrigin = __origNow();
  let __virtualNow = null;
  let __lastRafCb = null;
  const __rafQueue = [];
  const __origRaf = window.requestAnimationFrame.bind(window);

  performance.now = function(){
    return __virtualNow !== null ? (__pageOrigin + __virtualNow) : __origNow();
  };

  window.requestAnimationFrame = function(cb){
    if (typeof cb === 'function') __lastRafCb = cb;
    if (__virtualNow !== null) {
      return __rafQueue.length + 1;
    }
    __rafQueue.push(cb);
    return __origRaf(function(ts){
      const i = __rafQueue.indexOf(cb);
      if (i >= 0) __rafQueue.splice(i, 1);
      if (__virtualNow === null) {
        try { cb(ts); } catch (err) { __showErr(err); }
      }
    });
  };

  const __origGetCtx = HTMLCanvasElement.prototype.getContext;
  HTMLCanvasElement.prototype.getContext = function(type, attrs){
    if (type === 'webgl' || type === 'webgl2' || type === 'experimental-webgl') {
      attrs = Object.assign({}, attrs || {}, { preserveDrawingBuffer: true });
    }
    return __origGetCtx.call(this, type, attrs);
  };

  function __installThreePolyfill(obj){
    if (!obj || obj.CapsuleGeometry || !obj.CylinderGeometry) return;
    obj.CapsuleGeometry = class CapsuleGeometry extends obj.CylinderGeometry {
      constructor(radius, length, capSubdivisions, radialSegments){
        const r = radius == null ? 1 : radius;
        const l = length == null ? 1 : length;
        const seg = Math.max(6, radialSegments || 8);
        super(r, r, Math.max(0.001, l + r * 1.4), seg, 1, false);
      }
    };
  }

  let __threeRef = window.THREE;
  try {
    Object.defineProperty(window, 'THREE', {
      configurable: true,
      enumerable: true,
      get: function(){ return __threeRef; },
      set: function(v){
        __threeRef = v;
        __installThreePolyfill(v);
      }
    });
  } catch (_e) {}

  function __showErr(err){
    const msg = err && err.message ? err.message : String(err || 'Unknown error');
    let el = document.getElementById('__zf_err');
    if (!el && document.body) {
      el = document.createElement('div');
      el.id = '__zf_err';
      el.style.cssText = 'position:fixed;top:8px;left:8px;right:8px;z-index:99999;background:rgba(120,16,24,0.92);color:#fff;font:12px monospace;padding:8px 10px;border-radius:8px;';
      document.body.appendChild(el);
    }
    if (el) el.textContent = 'JS Error: ' + msg;
  }

  window.addEventListener('error', function(e){
    __showErr(e.error || e.message);
  });

  window.__renderFrame = function(frame, durationInFrames, fps){
    if (window.THREE) __installThreePolyfill(window.THREE);
    const safeFps = Math.max(1, fps || 60);
    const ms = (frame / safeFps) * 1000;
    __virtualNow = ms;
    if (__lastRafCb) {
      try { __lastRafCb(__pageOrigin + ms); } catch (err) { __showErr(err); }
    }
  };

  window.__capturePng = function(frame, durationInFrames, fps){
    window.__renderFrame(frame, durationInFrames, fps);
    const glCanvas = document.querySelector('canvas');
    if (!glCanvas) return '';
    try {
      const w = glCanvas.width || window.innerWidth || 720;
      const h = glCanvas.height || window.innerHeight || 1280;
      const out = document.createElement('canvas');
      out.width = w; out.height = h;
      const octx = out.getContext('2d');
      octx.drawImage(glCanvas, 0, 0, w, h);
      const cap = document.getElementById('caption');
      if (cap && cap.textContent && cap.textContent.trim()) {
        const text = cap.textContent.trim();
        const fs = Math.max(20, Math.min(48, Math.round(Math.min(w, h) * 0.05)));
        octx.font = '800 ' + fs + 'px Arial, sans-serif';
        octx.textAlign = 'center';
        octx.lineJoin = 'round';
        octx.lineWidth = Math.max(4, Math.round(fs * 0.18));
        octx.strokeStyle = '#18202b';
        octx.strokeText(text, w / 2, h * 0.89);
        octx.fillStyle = '#ffffff';
        octx.fillText(text, w / 2, h * 0.89);
      }
      return out.toDataURL('image/png');
    } catch (err) {
      __showErr(err);
      return '';
    }
  };
})();
</script>
""".trimIndent()

        val headCloseIdx = Regex("(?i)</head>").find(rawHtml)
        if (headCloseIdx != null) {
            return rawHtml.substring(0, headCloseIdx.range.first) +
                "\n" + bridge + "\n" +
                rawHtml.substring(headCloseIdx.range.first)
        }
        val headOpenIdx = Regex("(?i)<head[^>]*>").find(rawHtml)
        if (headOpenIdx != null) {
            return rawHtml.substring(0, headOpenIdx.range.last + 1) +
                "\n" + bridge + "\n" +
                rawHtml.substring(headOpenIdx.range.last + 1)
        }
        return "<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">$bridge</head><body>$rawHtml</body></html>"
    }

    private fun quoteJsString(s: String): String {
        val sb = StringBuilder("\"")
        s.forEach { ch ->
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        sb.append("\"")
        return sb.toString()
    }
}
