using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;

/// Turns the artwork picture into the adaptive icon's full-bleed layer. Used by make-launcher-icon.ps1.
/// C# 5 only: Windows PowerShell 5.1 compiles this.
public static class LauncherIcon
{
    static int[] Pixels(Bitmap b)
    {
        var area = new Rectangle(0, 0, b.Width, b.Height);
        var data = b.LockBits(area, ImageLockMode.ReadOnly, PixelFormat.Format32bppArgb);
        var px = new int[b.Width * b.Height];
        Marshal.Copy(data.Scan0, px, 0, px.Length);
        b.UnlockBits(data);
        return px;
    }

    static Bitmap FromPixels(int[] px, int size)
    {
        var b = new Bitmap(size, size, PixelFormat.Format32bppArgb);
        var area = new Rectangle(0, 0, size, size);
        var data = b.LockBits(area, ImageLockMode.WriteOnly, PixelFormat.Format32bppArgb);
        Marshal.Copy(px, 0, data.Scan0, px.Length);
        b.UnlockBits(data);
        return b;
    }

    public static Bitmap Resize(Image src, int size)
    {
        var b = new Bitmap(size, size, PixelFormat.Format32bppArgb);
        using (var g = Graphics.FromImage(b))
        using (var wrap = new ImageAttributes())
        {
            wrap.SetWrapMode(WrapMode.TileFlipXY); // no dark fringe at the edges
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            var target = new Rectangle(0, 0, size, size);
            g.DrawImage(src, target, 0, 0, src.Width, src.Height, GraphicsUnit.Pixel, wrap);
        }
        return b;
    }

    static int Mix(int a, int b, double t)
    {
        int result = unchecked((int)0xFF000000);
        for (int shift = 0; shift <= 16; shift += 8)
        {
            int ca = (a >> shift) & 0xFF, cb = (b >> shift) & 0xFF;
            result |= (int)Math.Round(ca + (cb - ca) * t) << shift;
        }
        return result;
    }

    /// face and radius: the artwork's flat face in the picture and its corner radius. left, top and view: the
    /// square of the picture that fills the visible 72 of the icon's 108 dp. The artwork is wider than it is
    /// tall, so that square sticks out above and below it: outside the face the nearest face pixel repeats,
    /// and the ring a launcher normally hides fades into a blur of the same colours.
    public static Bitmap Layer(Bitmap picture, Rectangle face, int radius, int left, int top, int view)
    {
        int size = view * 3 / 2, margin = view / 4, width = picture.Width;
        int[] src = Pixels(picture);
        var sharp = new int[size * size];
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
            {
                double sx = left - margin + x, sy = top - margin + y;
                double cx = Math.Min(Math.Max(sx, face.Left + radius), face.Right - radius);
                double cy = Math.Min(Math.Max(sy, face.Top + radius), face.Bottom - radius);
                double dx = sx - cx, dy = sy - cy, d = Math.Sqrt(dx * dx + dy * dy);
                if (d > radius) { sx = cx + dx * radius / d; sy = cy + dy * radius / d; }
                sharp[y * size + x] = src[(int)Math.Round(sy) * width + (int)Math.Round(sx)];
            }
        using (var full = FromPixels(sharp, size))
        using (var tiny = Resize(full, 48))
        using (var soft = Resize(tiny, size))
        {
            int[] blur = Pixels(soft);
            for (int i = 0; i < sharp.Length; i++)
            {
                double fromCentre = Math.Max(Math.Abs(i % size - size / 2.0), Math.Abs(i / size - size / 2.0));
                double t = Math.Min(Math.Max((fromCentre - view / 2.0 - 40) / 160, 0), 1);
                if (t > 0) sharp[i] = Mix(sharp[i], blur[i], t * t * (3 - 2 * t));
            }
        }
        return FromPixels(sharp, size);
    }

    /// What a launcher shows: the middle two thirds of the layer, cut to a squircle (a superellipse, a higher
    /// exponent is squarer) or, with exponent 2, to a circle.
    public static Bitmap Preview(Bitmap layer, int size, double exponent)
    {
        int margin = layer.Width / 6, view = layer.Width - 2 * margin;
        using (var visible = layer.Clone(new Rectangle(margin, margin, view, view), layer.PixelFormat))
        using (var small = Resize(visible, size))
        {
            int[] px = Pixels(small);
            for (int i = 0; i < px.Length; i++)
            {
                double x = Math.Abs((i % size + 0.5) / size * 2 - 1), y = Math.Abs((i / size + 0.5) / size * 2 - 1);
                double reach = Math.Pow(Math.Pow(x, exponent) + Math.Pow(y, exponent), 1 / exponent);
                double inside = Math.Min(Math.Max(0.5 + (1 - reach) * size / 2, 0), 1);
                px[i] = Mix(unchecked((int)0xFF202124), px[i], inside); // on a dark home screen
            }
            return FromPixels(px, size);
        }
    }
}
