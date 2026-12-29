// SPDX-License-Identifier: GPL-3.0-or-later
// The window: on one of its two pages, Mods and cutscenes, what is finished on this PC; the handheld and its code, and how far a transfer is. It only shows and asks; finding and
// sending are in Launcher.cs, Cutscenes.cs and Send.cs, and what it is drawn with in Look.cs. It looks for the handheld by itself, again and again until
// one waits; and it reads the launcher's folder again when the window comes to the front with nothing in its list.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Threading;
using System.Windows.Forms;

namespace ModSender
{
    sealed class Window : Form
    {
        const int LookAgainMs = 8000;

        readonly Look look = Look.OfWindows();
        readonly Label data, nothing, where, found, status, detail;
        readonly TableLayoutPanel list;
        readonly Panel listArea;
        readonly TextBox address = new TextBox(), code = new TextBox();
        readonly Button choose, find, send, ofMods, ofCutscenes;
        readonly Bar progress;
        readonly System.Windows.Forms.Timer again = new System.Windows.Forms.Timer { Interval = LookAgainMs };
        readonly Pace pace = new Pace();
        string folder, game; // (game: the one that was picked by hand; null: it is looked for)
        bool cutscenes; // (the page that is shown)
        bool looking, filling;
        string filled = ""; // (the address that was found, not typed)
        Transfer transfer; // (null: nothing is being sent)

        public Window(string folder)
        {
            Text = "WhiteRecomp Mod Sender";
            AutoScaleMode = AutoScaleMode.None; // (Look scales every length and font itself)
            BackColor = look.Back;
            ForeColor = look.Ink;
            Font = look.Body;
            Icon = look.Icon();
            int height = Math.Min(look.Px(660), Screen.PrimaryScreen.WorkingArea.Height - look.Px(60)); // (the list gives way on a low screen)
            ClientSize = new Size(look.Px(560), height);
            MinimumSize = new Size(Width, Math.Min(Height, look.Px(540)));

            TableLayoutPanel page = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 1, Padding = new Padding(look.Px(20), look.Px(14), look.Px(20), look.Px(18)) };
            page.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
            Controls.Add(page);

            ofMods = look.Tab("Mods");
            ofCutscenes = look.Tab("Cutscenes");
            ofMods.Click += delegate { Turn(false); };
            ofCutscenes.Click += delegate { Turn(true); };
            FlowLayoutPanel tabs = new FlowLayoutPanel { AutoSize = true, Dock = DockStyle.Fill, WrapContents = false };
            tabs.Controls.Add(ofMods);
            tabs.Controls.Add(ofCutscenes);
            Row(page, tabs, 0);

            // ---- what to send
            choose = look.Button("Choose folder...", false);
            choose.Click += delegate { if (transfer == null) Choose(); };
            Row(page, Beside(look.Words("1. Tick what to send", look.Heading, look.Ink), choose), 12);
            data = look.Words("", look.Small, look.Quiet);
            Row(page, data, 2);
            listArea = new Panel { Dock = DockStyle.Fill, AutoScroll = true };
            list = new TableLayoutPanel { Dock = DockStyle.Top, AutoSize = true, ColumnCount = 1 };
            list.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
            nothing = look.Words("", look.Body, look.Ink);
            listArea.Controls.Add(list);
            page.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
            listArea.Margin = new Padding(0, look.Px(8), 0, 0);
            page.Controls.Add(listArea);

            // ---- where to
            Row(page, look.Words("2. Open the page on the handheld, and type its code", look.Heading, look.Ink), 14);
            where = look.Words("", look.Body, look.Quiet);
            Row(page, where, 2);
            found = look.Words("", look.Body, look.Ink);
            Row(page, found, 8);
            TableLayoutPanel fields = new TableLayoutPanel { Dock = DockStyle.Fill, AutoSize = true, ColumnCount = 3, Margin = new Padding(0, look.Px(6), 0, 0) };
            fields.ColumnStyles.Add(new ColumnStyle(SizeType.AutoSize));
            fields.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
            fields.ColumnStyles.Add(new ColumnStyle(SizeType.AutoSize));
            look.Field(address);
            address.TextChanged += delegate
            {
                if (filling) return;
                filled = "";
                if (address.Text.Length > 0) Found("It goes to the address that you typed.", look.Quiet);
            };
            find = look.Button("Look again", false);
            find.Click += delegate { if (transfer == null) Search(true); };
            look.Field(code);
            code.Font = look.Code;
            code.CharacterCasing = CharacterCasing.Upper;
            code.MaxLength = 16;
            fields.Controls.Add(look.Beside("Code"), 0, 0);
            fields.Controls.Add(code, 1, 0);
            fields.SetColumnSpan(code, 2);
            fields.Controls.Add(look.Beside("Address"), 0, 1);
            fields.Controls.Add(address, 1, 1);
            fields.Controls.Add(find, 2, 1);
            code.AccessibleName = "Code";
            address.AccessibleName = "Address";
            Row(page, fields, 6);

            // ---- how it goes
            progress = new Bar(look) { Dock = DockStyle.Top, Height = look.Px(8) };
            Row(page, progress, 18);
            progress.Margin = new Padding(look.Px(2), look.Px(18), 0, 0); // (where the words above it begin)
            TableLayoutPanel said = new TableLayoutPanel { AutoSize = true, Dock = DockStyle.Fill, ColumnCount = 1, Margin = new Padding(0) };
            said.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
            status = look.Words("", look.Strong, look.Ink);
            detail = look.Words("", look.Small, look.Quiet);
            Row(said, status, 0);
            Row(said, detail, 1);
            send = look.Button("Send", true);
            send.Click += delegate { if (transfer == null) Send(); else transfer.Cancel(); };
            Row(page, Beside(said, send), 10);
            AcceptButton = send;

            again.Tick += delegate { if (filled.Length == 0 && transfer == null) Search(false); };
            this.folder = folder;
            Turn(false);
            Shown += delegate { code.Focus(); Search(true); again.Start(); };
            Activated += delegate { if (transfer == null && (cutscenes || this.folder != null) && Rows().Count == 0) Show(this.folder); };
            FormClosing += delegate { again.Stop(); if (transfer != null) transfer.Cancel(); };
        }

        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            look.Title(this);
        }

        void Row(TableLayoutPanel column, Control what, int gap)
        {
            what.Margin = new Padding(0, look.Px(gap), 0, 0);
            column.RowStyles.Add(new RowStyle(SizeType.AutoSize));
            column.Controls.Add(what);
        }

        /// Words that take the width there is, and a button at their right.
        TableLayoutPanel Beside(Control words, Button button)
        {
            TableLayoutPanel both = new TableLayoutPanel { Dock = DockStyle.Fill, AutoSize = true, ColumnCount = 2 };
            both.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
            both.ColumnStyles.Add(new ColumnStyle(SizeType.AutoSize));
            words.Margin = new Padding(0);
            both.Controls.Add(words, 0, 0);
            both.Controls.Add(button, 1, 0);
            return both;
        }

        // ---- what to send

        List<ModRow> Rows()
        {
            List<ModRow> rows = new List<ModRow>();
            foreach (Control control in list.Controls) if (control is ModRow) rows.Add((ModRow)control);
            return rows;
        }

        List<Mod> Ticked()
        {
            List<Mod> ticked = new List<Mod>();
            foreach (ModRow row in Rows()) if (row.Checked) ticked.Add(row.Mod);
            return ticked;
        }

        void Turn(bool toCutscenes)
        {
            if (transfer != null) return;
            cutscenes = toCutscenes;
            look.Lit(ofMods, !cutscenes);
            look.Lit(ofCutscenes, cutscenes);
            where.Text = (cutscenes ? "In WhiteRecomp there: Settings, Cutscenes. Choose \"I\u2019ll send them from my PC\", then press \"Receive from a PC\"."
                : "In WhiteRecomp there: Settings, Mods, \"Receive from a PC\".")
                + " Keep that page open. The PC and the handheld have to be on the same network, or the handheld shares its connection by USB cable.";
            Tell("", look.Ink, "");
            progress.Set(0, 0);
            Show(folder);
        }

        /// The page's list, and why it is empty.
        List<Mod> Finished(out string empty)
        {
            if (!cutscenes)
            {
                data.Text = folder == null ? "" : "Made by WhiteRecomp for Windows, in " + Short(folder);
                empty = folder == null ? "WhiteRecomp for Windows wasn't found on this PC. Press \"Choose folder\" and pick the folder it is in."
                    : "No finished mods here yet. Make them in WhiteRecomp for Windows, under \"Features & Mods\": HD Textures, HD Models+ or Body "
                        + "Sculpting. Then come back to this window.";
                return folder == null ? new List<Mod>() : Launcher.Mods(folder);
            }
            string from = game ?? Cutscenes.Game(folder);
            data.Text = from == null ? "" : "English cutscenes, in the quality of WhiteRecomp for Windows. What the handheld has already isn't sent. From " + Short(from);
            empty = from == null ? "The game wasn't found on this PC. Press \"Choose folder\" and pick its folder, FINAL FANTASY XIII."
                : "No finished cutscenes here yet. Make them in WhiteRecomp for Windows with \"Convert Movies\". Then come back to this window.";
            return from == null ? new List<Mod>() : Cutscenes.Finished(from);
        }

        void Show(string from)
        {
            folder = from;
            list.SuspendLayout();
            list.Controls.Clear();
            string empty;
            try
            {
                foreach (Mod mod in Finished(out empty))
                {
                    ModRow row = new ModRow(look, mod);
                    row.CheckedChanged += delegate { Total(); };
                    row.Margin = new Padding(0, 0, 0, look.Px(6));
                    list.Controls.Add(row);
                    empty = null;
                }
            }
            catch (Exception e) { empty = "This folder can't be read: " + e.Message; }
            if (empty != null)
            {
                nothing.Text = empty;
                nothing.Margin = new Padding(0, look.Px(4), 0, 0);
                list.Controls.Add(nothing);
            }
            list.ResumeLayout();
            Total();
        }

        /// The button says how much it sends.
        void Total()
        {
            long bytes = 0;
            foreach (Mod mod in Ticked()) bytes += mod.Bytes;
            if (transfer == null) send.Text = bytes == 0 ? "Send" : "Send " + Launcher.Size(bytes);
        }

        static string Short(string path)
        {
            return path.Length <= 46 ? path : "..." + path.Substring(path.Length - 43);
        }

        void Choose()
        {
            using (FolderBrowserDialog dialog = new FolderBrowserDialog())
            {
                dialog.Description = cutscenes ? "The game's folder, FINAL FANTASY XIII." : "The folder that WhiteRecomp for Windows is in, or its data folder (WhiteRecomp_data).";
                dialog.ShowNewFolderButton = false;
                if (dialog.ShowDialog(this) != DialogResult.OK) return;
                if (!cutscenes) { Show(Launcher.Resolve(dialog.SelectedPath)); return; }
                if (Cutscenes.IsGame(dialog.SelectedPath))
                {
                    game = dialog.SelectedPath;
                    Show(folder);
                }
                else Tell("That isn't the game's folder.", look.Bad, "It has the folder white_data in it.");
            }
        }

        // ---- where to

        /// <param name="told">whether the window says that it looks: not each time it does so by itself</param>
        void Search(bool told)
        {
            if (looking) return;
            looking = true;
            if (told) Found("Looking for your handheld...", look.Quiet);
            new Thread(delegate()
            {
                List<string> waiting = new List<string>();
                try { waiting = Find.Waiting(Find.Neighbours()); }
                catch (Exception) { } // (no network: nothing is found, and it looks again)
                Later(delegate { looking = false; Took(waiting); });
            }) { IsBackground = true }.Start();
        }

        void Took(List<string> waiting)
        {
            if (transfer != null) return;
            bool own = address.Text.Length > 0 && filled.Length == 0; // (typed by the Player: it stays)
            if (waiting.Count == 0)
            {
                Found(own ? "It goes to the address that you typed." : "Not found yet. Is that page open? Else type the address that it shows.", look.Quiet);
                return;
            }
            filling = true;
            if (!own) address.Text = filled = waiting[0];
            filling = false;
            Found(waiting.Count == 1 ? "Your handheld is found. Type the code that it shows." : "Several handhelds wait: " + String.Join(", ", waiting.ToArray()) + ". Type the address that yours shows, and its code.", look.Good);
        }

        void Found(string words, Color color)
        {
            found.Text = words;
            found.ForeColor = color;
        }

        // ---- sending

        void Tell(string words, Color color, string more)
        {
            status.Text = words;
            status.ForeColor = color;
            detail.Text = more;
        }

        void Send()
        {
            List<Mod> ticked = Ticked();
            if (ticked.Count == 0) { Tell("Tick at least one " + (cutscenes ? "file" : "mod") + ".", look.Bad, ""); return; }
            if (address.Text.Trim().Length == 0)
            {
                Tell("No handheld yet.", look.Bad, "Open \"Receive from a PC\" there, or type the address that it shows.");
                address.Focus();
                return;
            }
            if (Transfer.Normal(code.Text).Length == 0) { Tell("Type the code that the handheld shows.", look.Bad, ""); code.Focus(); return; }
            string to = address.Text, with = code.Text;
            bool films = cutscenes;
            Transfer sending = new Transfer();
            transfer = sending;
            Busy(true);
            Tell("", look.Ink, "");
            Found("Sending to " + to.Trim() + ". It goes on with the handheld's screen off, too.", look.Good);
            DateTime shown = DateTime.MinValue;
            sending.Say = words => Later(delegate { pace.Begin(); Tell(words, look.Ink, ""); });
            sending.At = (done, total) =>
            {
                DateTime now = DateTime.UtcNow;
                if (done < total && (now - shown).TotalMilliseconds < 200) return;
                shown = now;
                Later(delegate
                {
                    if (transfer != sending) return;
                    progress.Set(done, total);
                    detail.Text = pace.At(done, total);
                });
            };
            new Thread(delegate()
            {
                string end;
                bool all = false, whole = false;
                try
                {
                    end = String.Join("\n", (films ? sending.SendCutscenes(to, with, ticked, out all) : sending.Send(to, with, ticked, out all)).ToArray());
                    whole = all; // (it says so of what came before a break, too)
                }
                catch (SendFailed e) { end = e.Message; }
                catch (Exception e) { end = "It couldn't be sent: " + e.Message; }
                Later(delegate
                {
                    transfer = null;
                    Busy(false);
                    Ended(end, whole);
                });
            }) { IsBackground = true }.Start();
        }

        void Ended(string end, bool all)
        {
            if (all)
            {
                progress.Set(1, 1);
                foreach (ModRow row in Rows()) row.Checked = false; // (or the button would offer the same again)
                Tell("Done. You can close this window.", look.Good, end);
                Found("", look.Quiet);
                return;
            }
            progress.Set(0, 0);
            Tell(end, look.Bad, "");
            Found("", look.Quiet);
            if (end.IndexOf("code", StringComparison.OrdinalIgnoreCase) >= 0) { code.Focus(); code.SelectAll(); }
            else send.Focus();
            // (the page there may have been closed, and may come back with another address)
            if (filled.Length > 0)
            {
                filling = true;
                address.Text = filled = "";
                filling = false;
                Search(true);
            }
        }

        void Busy(bool busy)
        {
            // (not switched off, which Windows draws in a gray that can't be read on a dark window)
            list.Enabled = !busy;
            foreach (ModRow row in Rows()) row.Invalidate();
            address.ReadOnly = code.ReadOnly = busy;
            address.BackColor = code.BackColor = look.Surface;
            address.ForeColor = code.ForeColor = choose.ForeColor = find.ForeColor = busy ? look.Quiet : look.Ink;
            (cutscenes ? ofMods : ofCutscenes).ForeColor = busy ? look.Quiet : look.Ink;
            if (busy) send.Text = "Cancel";
            else Total();
        }

        void Later(MethodInvoker what)
        {
            try { if (IsHandleCreated && !IsDisposed) BeginInvoke(what); }
            catch (InvalidOperationException) { } // (the window was closed meanwhile)
        }
    }

    /// How far it is in words, with the time left by what the last half minute did.
    sealed class Pace
    {
        readonly Queue<KeyValuePair<DateTime, long>> past = new Queue<KeyValuePair<DateTime, long>>();

        /// Something else begins, which goes at another pace.
        public void Begin()
        {
            past.Clear();
        }

        public string At(long done, long total)
        {
            DateTime now = DateTime.UtcNow;
            past.Enqueue(new KeyValuePair<DateTime, long>(now, done));
            while ((now - past.Peek().Key).TotalSeconds > 30) past.Dequeue();
            string far = Launcher.Size(done) + " of " + Launcher.Size(total);
            double seconds = (now - past.Peek().Key).TotalSeconds;
            long moved = done - past.Peek().Value;
            if (seconds < 3 || moved <= 0 || done >= total) return far;
            double left = (total - done) / (moved / seconds);
            if (left < 60) return far + ", less than a minute left";
            int minutes = (int)Math.Ceiling(left / 60);
            return far + ", about " + (minutes < 100 ? minutes + " minutes" : Math.Round(minutes / 60.0) + " hours") + " left";
        }
    }
}
