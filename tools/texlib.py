"""Procedural texture helpers for Project Wilderness.

All noise is generated in the Fourier domain, so every texture tiles seamlessly.
Normal/specular maps follow the LabPBR 1.3 convention read by Iris shader packs:
  _n.png: R,G = tangent-space normal XY, B = material AO, A = height
  _s.png: R = perceptual smoothness, G = F0 (0-229 dielectric), B = porosity (0-64)
          or subsurface scattering (65-255), A = emission (255 = none)
"""
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter


def rng(seed):
    return np.random.default_rng(seed)


def fnoise(size, beta=2.0, aniso=(1.0, 1.0), seed=0, lowcut=1.0):
    """Tileable fractal (1/f^beta) noise in [0,1]. aniso=(sx,sy) stretches features:
    larger sy => features longer vertically."""
    r = rng(seed)
    white = r.standard_normal((size, size))
    fy = np.fft.fftfreq(size)[:, None] * size
    fx = np.fft.fftfreq(size)[None, :] * size
    f = np.sqrt((fx * aniso[0]) ** 2 + (fy * aniso[1]) ** 2)
    f[0, 0] = 1.0
    amp = 1.0 / np.power(np.maximum(f, lowcut), beta / 2.0)
    amp[0, 0] = 0
    out = np.real(np.fft.ifft2(np.fft.fft2(white) * amp))
    out -= out.min()
    out /= max(out.max(), 1e-9)
    return out


def band_noise(size, freq, width=0.5, aniso=(1.0, 1.0), seed=0):
    """Tileable noise concentrated around one spatial frequency (cycles per tile)."""
    r = rng(seed)
    white = r.standard_normal((size, size))
    fy = np.fft.fftfreq(size)[:, None] * size
    fx = np.fft.fftfreq(size)[None, :] * size
    f = np.sqrt((fx * aniso[0]) ** 2 + (fy * aniso[1]) ** 2)
    amp = np.exp(-((f - freq) / (freq * width)) ** 2)
    amp[0, 0] = 0
    out = np.real(np.fft.ifft2(np.fft.fft2(white) * amp))
    out -= out.min()
    out /= max(out.max(), 1e-9)
    return out


def worley(size, npts, seed=0, aniso=(1.0, 1.0), jitter=1.0, warp=0.0):
    """Tileable Worley noise. Returns (F1, F2, cell_id) with distances normalised.
    warp > 0 domain-warps the lookup (in pixels) for irregular, organic cell shapes."""
    r = rng(seed)
    pts = r.random((npts, 2)) * size
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float64)
    if warp > 0:
        xx = (xx + (fnoise(size, 4.0, seed=seed + 101) - 0.5) * warp) % size
        yy = (yy + (fnoise(size, 4.0, seed=seed + 102) - 0.5) * warp) % size
    f1 = np.full((size, size), 1e9)
    f2 = np.full((size, size), 1e9)
    cid = np.zeros((size, size), dtype=np.int32)
    for i, (px, py) in enumerate(pts):
        dx = np.abs(xx - px)
        dx = np.minimum(dx, size - dx) * aniso[0]
        dy = np.abs(yy - py)
        dy = np.minimum(dy, size - dy) / aniso[1]
        d = np.sqrt(dx * dx + dy * dy)
        closer = d < f1
        f2 = np.where(closer, f1, np.minimum(f2, d))
        cid = np.where(closer, i, cid)
        f1 = np.where(closer, d, f1)
    scale = size / math.sqrt(npts)
    return f1 / scale, f2 / scale, cid


def norm(a):
    a = a - a.min()
    return a / max(a.max(), 1e-9)


def ramp(t, stops):
    """Map t in [0,1] through a list of (pos, (r,g,b)) colour stops."""
    t = np.clip(t, 0, 1)
    out = np.zeros(t.shape + (3,))
    pos = [s[0] for s in stops]
    cols = np.array([s[1] for s in stops], dtype=np.float64)
    for c in range(3):
        out[..., c] = np.interp(t, pos, cols[:, c])
    return out


def jitter_color(rgb, seed, amount=8.0, size=None):
    n = fnoise(rgb.shape[0], 1.0, seed=seed) - 0.5
    return rgb + n[..., None] * amount


def to_img(rgb, alpha=None):
    rgb = np.clip(rgb, 0, 255).astype(np.uint8)
    if alpha is None:
        return Image.fromarray(rgb, "RGB").convert("RGBA")
    a = np.clip(alpha, 0, 255).astype(np.uint8)
    return Image.fromarray(np.dstack([rgb, a]), "RGBA")


def normal_map(height, strength=4.0, ao=None, alpha_mask=None):
    """LabPBR normal map from a tileable height field (0..1)."""
    h = height.astype(np.float64)
    dx = (np.roll(h, -1, axis=1) - np.roll(h, 1, axis=1)) * 0.5
    dy = (np.roll(h, -1, axis=0) - np.roll(h, 1, axis=0)) * 0.5
    nx = -dx * strength
    ny = dy * strength  # +Y up in tangent space (image rows go down)
    nz = np.ones_like(h)
    l = np.sqrt(nx * nx + ny * ny + nz * nz)
    nx, ny = nx / l, ny / l
    if ao is None:
        # cavity AO: darker where height is below its local average
        blur = np.array(Image.fromarray((h * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(3))) / 255.0
        ao = np.clip(1.0 - np.maximum(blur - h, 0) * 3.0, 0.35, 1.0)
    r = (nx * 0.5 + 0.5) * 255
    g = (ny * 0.5 + 0.5) * 255
    b = ao * 255
    a = np.clip(h, 0.02, 1.0) * 255
    if alpha_mask is not None:
        a = np.where(alpha_mask > 0, a, 0)
    return Image.fromarray(np.dstack([r, g, b, a]).astype(np.uint8), "RGBA")


def spec_map(smooth, f0=10, porosity_or_sss=0, alpha_mask=None):
    """LabPBR specular map. smooth: array/float 0..1. porosity_or_sss: 0..255 per LabPBR."""
    shape = smooth.shape if hasattr(smooth, "shape") else None
    if shape is None:
        raise ValueError("smooth must be an array")
    r = np.clip(smooth, 0, 1) * 255
    g = np.full(shape, f0)
    b = np.broadcast_to(np.asarray(porosity_or_sss, dtype=np.float64), shape)
    a = np.full(shape, 255.0)
    if alpha_mask is not None:
        a = np.where(alpha_mask > 0, 255, 0)
    return Image.fromarray(np.dstack([r, g, b, a]).astype(np.uint8), "RGBA")


def tile_draw(size, ss, draw_fn):
    """Draw with supersampling on a 3x3 tiled canvas so shapes wrap seamlessly.
    draw_fn(draw, scale, offset_x, offset_y) is called for each of the 9 tile offsets."""
    big = size * ss
    canvas = Image.new("RGBA", (big * 3, big * 3), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)
    draw_fn(d, ss, big)
    crop = canvas.crop((big, big, big * 2, big * 2))
    return crop


def downsample_cutout(img, size, threshold=110):
    """Downsample an RGBA supersampled image to size and make alpha binary (for cutout)."""
    small = img.resize((size, size), Image.LANCZOS)
    arr = np.array(small).astype(np.float64)
    a = arr[..., 3]
    # un-premultiply colour where alpha is partial so edges are not dark
    arr[..., 3] = np.where(a >= threshold, 255, 0)
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")


def bleed_rgb(img, iterations=4):
    """Fill transparent pixels' RGB with neighbouring colours so mipmaps don't get dark halos."""
    arr = np.array(img).astype(np.float64)
    rgb = arr[..., :3]
    mask = arr[..., 3] > 0
    filled = rgb.copy()
    m = mask.copy()
    for _ in range(iterations * 4):
        if m.all():
            break
        acc = np.zeros_like(filled)
        cnt = np.zeros(m.shape)
        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            sm = np.roll(np.roll(m, dy, 0), dx, 1)
            sf = np.roll(np.roll(filled, dy, 0), dx, 1)
            acc += sf * sm[..., None]
            cnt += sm
        newm = (~m) & (cnt > 0)
        filled[newm] = acc[newm] / cnt[newm][..., None]
        m = m | newm
    arr[..., :3] = filled
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")
