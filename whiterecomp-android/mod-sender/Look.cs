// SPDX-License-Identifier: GPL-3.0-or-later
// What the window is drawn with: the colors of the App in the system's dark look, lighter ones of the same kind in its light look, and
// the system's own where it asks for a high contrast. Every length and font goes by the screen's scale, so that it is sharp on any.
using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Windows.Forms;
using Microsoft.Win32;

namespace ModSender
{
    sealed class Look
    {
        public Color Back, Surface, Edge, Ink, Quiet, Accent, OnAccent, Good, Bad;
        public readonly Font Body, Small, Strong, Heading, Code;
        readonly bool dark;
        readonly float scale;

        Look(bool dark)
        {
            this.dark = dark;
            using (Graphics screen = Graphics.FromHwnd(IntPtr.Zero)) scale = screen.DpiX / 96f;
            string family = SystemFonts.MessageBoxFont.FontFamily.Name;
            Body = new Font(family, 9.5f);
            Small = new Font(family, 9f);
            Strong = new Font(family, 10f, FontStyle.Bold);
            Heading = new Font(family, 11.5f, FontStyle.Bold);
            Code = new Font("Consolas", 16f, FontStyle.Bold);
        }

        public static Look OfWindows()
        {
            if (SystemInformation.HighContrast)
            {
                return new Look(false)
                {
                    Back = SystemColors.Window, Surface = SystemColors.Window, Edge = SystemColors.WindowText, Ink = SystemColors.WindowText,
                    Quiet = SystemColors.WindowText, Accent = SystemColors.Highlight, OnAccent = SystemColors.HighlightText,
                    Good = SystemColors.WindowText, Bad = SystemColors.WindowText
                };
            }
            object light = null;
            try { light = Registry.GetValue("HKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "AppsUseLightTheme", 1); }
            catch (Exception) { } // (it can't be read: light, as Windows is by itself)
            if (light is int && (int)light == 0)
            {
                return new Look(true)
                {
                    Back = Color.FromArgb(0x15, 0x1B, 0x24), Surface = Color.FromArgb(0x20, 0x2A, 0x38), Edge = Color.FromArgb(0x4A, 0x5A, 0x70),
                    Ink = Color.FromArgb(0xF2, 0xF6, 0xFA), Quiet = Color.FromArgb(0xA3, 0xB1, 0xC2), Accent = Color.FromArgb(0x9F, 0xD8, 0xF0),
                    OnAccent = Color.FromArgb(0x0B, 0x0F, 0x15), Good = Color.FromArgb(0x9F, 0xD8, 0xF0), Bad = Color.FromArgb(0xFF, 0xC1, 0x07)
                };
            }
            return new Look(false)
            {
                Back = Color.FromArgb(0xF7, 0xF9, 0xFB), Surface = Color.White, Edge = Color.FromArgb(0xA9, 0xB6, 0xC4),
                Ink = Color.FromArgb(0x14, 0x1A, 0x22), Quiet = Color.FromArgb(0x51, 0x5E, 0x6D), Accent = Color.FromArgb(0x1F, 0x64, 0x8C),
                OnAccent = Color.White, Good = Color.FromArgb(0x1F, 0x64, 0x8C), Bad = Color.FromArgb(0xA8, 0x36, 0x00)
            };
        }

        public int Px(int length)
        {
            return (int)Math.Round(length * scale);
        }

        /// Words that wrap at the width they are given.
        public Label Words(string text, Font font, Color color)
        {
            return new Label { Text = text, Font = font, ForeColor = color, AutoSize = true, Dock = DockStyle.Fill, UseMnemonic = false, TextAlign = ContentAlignment.MiddleLeft };
        }

        /// What a field is called, before it.
        public Label Beside(string text)
        {
            return new Label { Text = text, Font = Body, ForeColor = Ink, AutoSize = true, Anchor = AnchorStyles.Left, Margin = new Padding(0, 0, Px(12), 0) };
        }

        /// One of the two pages' names: the one that is shown is lit.
        public Button Tab(string text)
        {
            Button tab = Button(text, false);
            tab.Margin = new Padding(0, 0, Px(8), 0);
            return tab;
        }

        public void Lit(Button tab, bool on)
        {
            tab.BackColor = on ? Accent : Surface;
            tab.ForeColor = on ? OnAccent : Ink;
        }

        public Button Button(string text, bool main)
        {
            Button button = new Button
            {
                Text = text, Font = main ? Strong : Body, AutoSize = true, FlatStyle = FlatStyle.Flat, UseVisualStyleBackColor = false,
                BackColor = main ? Accent : Surface, ForeColor = main ? OnAccent : Ink, Anchor = AnchorStyles.Right,
                Padding = new Padding(Px(main ? 14 : 8), Px(main ? 6 : 2), Px(main ? 14 : 8), Px(main ? 6 : 2)), Margin = new Padding(Px(12), 0, 0, 0)
            };
            button.FlatAppearance.BorderColor = main ? Accent : Edge;
            // (the one with the keyboard's focus has an edge of the ink's color)
            button.GotFocus += delegate { button.FlatAppearance.BorderColor = Ink; };
            button.LostFocus += delegate { button.FlatAppearance.BorderColor = main ? Accent : Edge; };
            return button;
        }

        public void Field(TextBox field)
        {
            field.BackColor = Surface;
            field.ForeColor = Ink;
            field.Anchor = AnchorStyles.Left | AnchorStyles.Right;
            field.Margin = new Padding(0, Px(3), 0, Px(3));
            field.BorderStyle = BorderStyle.FixedSingle;
        }

        [DllImport("dwmapi.dll")]
        static extern int DwmSetWindowAttribute(IntPtr window, int attribute, ref int value, int size);

        /// The title bar dark too: Windows 10 of 2004 and newer know the number 20, the ones before 19, and older ones neither.
        public void Title(Form form)
        {
            if (!dark) return;
            int on = 1;
            try { if (DwmSetWindowAttribute(form.Handle, 20, ref on, 4) != 0) DwmSetWindowAttribute(form.Handle, 19, ref on, 4); }
            catch (DllNotFoundException) { }
            catch (EntryPointNotFoundException) { }
        }

        /// An arrow into a tray: what the program does.
        public Icon Icon()
        {
            using (Bitmap drawn = new Bitmap(32, 32))
            {
                using (Graphics g = Graphics.FromImage(drawn))
                using (GraphicsPath tile = Round(new Rectangle(1, 1, 30, 30), 7))
                using (Brush ground = new SolidBrush(Color.FromArgb(0x20, 0x2A, 0x38)))
                using (Pen line = new Pen(Color.FromArgb(0x9F, 0xD8, 0xF0), 3f))
                {
                    g.SmoothingMode = SmoothingMode.AntiAlias;
                    g.FillPath(ground, tile);
                    g.DrawLines(line, new Point[] { new Point(8, 19), new Point(8, 25), new Point(24, 25), new Point(24, 19) });
                    g.DrawLine(line, 16, 6, 16, 19);
                    g.DrawLines(line, new Point[] { new Point(10, 14), new Point(16, 20), new Point(22, 14) });
                }
                return System.Drawing.Icon.FromHandle(drawn.GetHicon());
            }
        }

        public static GraphicsPath Round(Rectangle r, int radius)
        {
            GraphicsPath path = new GraphicsPath();
            int d = Math.Max(1, radius * 2);
            path.AddArc(r.X, r.Y, d, d, 180, 90);
            path.AddArc(r.Right - d, r.Y, d, d, 270, 90);
            path.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90);
            path.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
            path.CloseFigure();
            return path;
        }
    }

    /// A Mod to tick, or one of the game's files with cutscenes: its name, and below it its size and what is in it. A check box to the keyboard and to a screen reader.
    sealed class ModRow : CheckBox
    {
        public readonly Mod Mod;
        readonly Look look;
        readonly string about;

        /// says: what stands below its name; null for its size and what is in it
        public ModRow(Look look, Mod mod, string says)
        {
            this.look = look;
            Mod = mod;
            about = says ?? Launcher.Size(mod.Bytes) + (mod.Voices.Length == 0 ? "" : ", for " + mod.Voices + " voices")
                + (mod.About.Length == 0 ? "" : mod.Id == 1 || mod.Index != null ? ", " + mod.About : ", for " + mod.About);
            Text = mod.Label + ", " + about;
            Checked = true;
            AutoSize = false;
            Dock = DockStyle.Fill;
            Height = look.Px(48);
            Cursor = Cursors.Hand;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            Graphics g = e.Graphics;
            g.Clear(look.Back);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            Rectangle all = new Rectangle(0, 0, Width - 1, Height - 1);
            using (GraphicsPath path = Look.Round(all, look.Px(6)))
            using (Brush ground = new SolidBrush(look.Surface))
            using (Pen edge = new Pen(Focused ? look.Accent : look.Edge, look.Px(1)))
            {
                g.FillPath(ground, path);
                g.DrawPath(edge, path);
            }
            int side = look.Px(18);
            Rectangle box = new Rectangle(look.Px(14), (Height - side) / 2, side, side);
            Color tick = Enabled ? look.Accent : look.Quiet;
            using (GraphicsPath path = Look.Round(box, look.Px(3)))
            using (Brush fill = new SolidBrush(tick))
            using (Pen line = new Pen(tick, look.Px(1)))
            using (Pen mark = new Pen(look.OnAccent, look.Px(2)))
            {
                if (Checked)
                {
                    g.FillPath(fill, path);
                    g.DrawLines(mark, new PointF[] { new PointF(box.X + side * 0.22f, box.Y + side * 0.52f), new PointF(box.X + side * 0.43f, box.Y + side * 0.72f),
                        new PointF(box.X + side * 0.78f, box.Y + side * 0.3f) });
                }
                else g.DrawPath(line, path);
            }
            int left = box.Right + look.Px(12), half = Height / 2;
            TextFormatFlags flags = TextFormatFlags.Left | TextFormatFlags.NoPrefix | TextFormatFlags.EndEllipsis | TextFormatFlags.SingleLine;
            TextRenderer.DrawText(g, Mod.Label, look.Strong, new Rectangle(left, look.Px(4), Width - left - look.Px(8), half - look.Px(4)), look.Ink, flags | TextFormatFlags.Bottom);
            TextRenderer.DrawText(g, about, look.Small, new Rectangle(left, half, Width - left - look.Px(8), half - look.Px(3)), look.Quiet, flags | TextFormatFlags.Top);
        }
    }

    /// How far it is, as the App draws it.
    sealed class Bar : Control
    {
        readonly Look look;
        double part;

        public Bar(Look look)
        {
            this.look = look;
            AccessibleRole = AccessibleRole.ProgressBar;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            SetStyle(ControlStyles.Selectable, false);
        }

        public void Set(long done, long total)
        {
            part = total <= 0 ? 0 : Math.Max(0, Math.Min(1, (double)done / total));
            AccessibleDescription = Math.Round(part * 100) + " %";
            Invalidate();
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            Graphics g = e.Graphics;
            g.Clear(look.Back);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            Rectangle all = new Rectangle(0, 0, Width - 1, Height - 1);
            using (GraphicsPath path = Look.Round(all, Height / 2 - 1))
            using (Brush ground = new SolidBrush(look.Surface))
            using (Brush fill = new SolidBrush(look.Accent))
            using (Pen edge = new Pen(look.Edge, look.Px(1)))
            {
                g.FillPath(ground, path);
                g.SetClip(new Rectangle(0, 0, (int)(Width * part), Height));
                g.FillPath(fill, path);
                g.ResetClip();
                g.DrawPath(edge, path);
            }
        }
    }
}
