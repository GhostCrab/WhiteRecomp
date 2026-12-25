// SPDX-License-Identifier: GPL-3.0-or-later
// The window: what is finished on this PC, the handheld's address and code, and how far a transfer is. It only shows and asks; finding
// and sending are in Launcher.cs and Send.cs.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Threading;
using System.Windows.Forms;

namespace ModSender
{
    sealed class Window : Form
    {
        readonly Label data = new Label(), status = new Label();
        readonly CheckedListBox mods = new CheckedListBox();
        readonly ComboBox address = new ComboBox();
        readonly TextBox code = new TextBox();
        readonly Button choose = new Button(), find = new Button(), send = new Button();
        readonly ProgressBar progress = new ProgressBar();
        Transfer transfer; // (null: nothing is being sent)

        public Window(string folder)
        {
            Text = "WhiteRecomp Mod Sender";
            Font = SystemFonts.MessageBoxFont;
            AutoScaleDimensions = new SizeF(96, 96);
            AutoScaleMode = AutoScaleMode.Dpi;
            ClientSize = new Size(520, 440);
            MinimumSize = Size;
            TableLayoutPanel column = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 3, Padding = new Padding(12) };
            column.ColumnStyles.Add(new ColumnStyle(SizeType.AutoSize));
            column.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
            column.ColumnStyles.Add(new ColumnStyle(SizeType.AutoSize));
            Controls.Add(column);

            data.AutoSize = true;
            data.Margin = new Padding(3, 6, 3, 6);
            choose.Text = "Choose folder...";
            choose.AutoSize = true;
            choose.Click += delegate { Choose(); };
            column.Controls.Add(data, 0, 0);
            column.SetColumnSpan(data, 2);
            column.Controls.Add(choose, 2, 0);

            mods.Dock = DockStyle.Fill;
            mods.CheckOnClick = true;
            mods.IntegralHeight = false;
            mods.HorizontalScrollbar = true;
            column.RowStyles.Add(new RowStyle(SizeType.AutoSize));
            column.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
            column.Controls.Add(mods, 0, 1);
            column.SetColumnSpan(mods, 3);

            column.Controls.Add(Word("On the handheld, open Settings, Mods, \"Receive from a PC\"."), 0, 2);
            column.SetColumnSpan(column.GetControlFromPosition(0, 2), 3);
            column.Controls.Add(Word("Address"), 0, 3);
            address.Dock = DockStyle.Fill;
            column.Controls.Add(address, 1, 3);
            find.Text = "Look for it";
            find.AutoSize = true;
            find.Click += delegate { Look(); };
            column.Controls.Add(find, 2, 3);
            column.Controls.Add(Word("Code"), 0, 4);
            code.Dock = DockStyle.Fill;
            code.CharacterCasing = CharacterCasing.Upper;
            code.MaxLength = 16;
            column.Controls.Add(code, 1, 4);
            send.AutoSize = true;
            send.Text = "Send";
            send.Click += delegate { if (transfer == null) Send(); else transfer.Cancel(); };
            column.Controls.Add(send, 2, 4);
            progress.Dock = DockStyle.Fill;
            progress.Maximum = 1000;
            column.Controls.Add(progress, 0, 5);
            column.SetColumnSpan(progress, 3);
            status.AutoSize = true;
            status.MaximumSize = new Size(490, 0);
            status.Margin = new Padding(3, 8, 3, 3);
            column.Controls.Add(status, 0, 6);
            column.SetColumnSpan(status, 3);
            AcceptButton = send;

            Show(folder);
            Shown += delegate { Look(); };
            FormClosing += delegate { if (transfer != null) transfer.Cancel(); };
        }

        static Label Word(string text)
        {
            return new Label { Text = text, AutoSize = true, Anchor = AnchorStyles.Left, Margin = new Padding(3, 6, 3, 6) };
        }

        void Show(string folder)
        {
            mods.Items.Clear();
            if (folder == null)
            {
                data.Text = "The launcher's folder wasn't found. Choose it.";
                return;
            }
            data.Text = "Launcher's folder: " + Short(folder);
            try
            {
                foreach (Mod mod in Launcher.Mods(folder)) mods.Items.Add(mod, true);
                if (mods.Items.Count == 0) status.Text = "No finished mods there. Make them in WhiteRecomp for Windows first, or choose another folder.";
                else status.Text = "Tick what to send.";
            }
            catch (Exception e) { status.Text = "That folder can't be read: " + e.Message; }
        }

        static string Short(string path)
        {
            return path.Length <= 50 ? path : "..." + path.Substring(path.Length - 47);
        }

        void Choose()
        {
            using (FolderBrowserDialog dialog = new FolderBrowserDialog())
            {
                dialog.Description = "The folder of WhiteRecomp's launcher, or its data folder (WhiteRecomp_data).";
                dialog.ShowNewFolderButton = false;
                if (dialog.ShowDialog(this) == DialogResult.OK) Show(Launcher.Resolve(dialog.SelectedPath));
            }
        }

        void Look()
        {
            find.Enabled = false;
            status.Text = "Looking for the handheld...";
            new Thread(delegate()
            {
                List<string> found = Find.Waiting(Find.Neighbours());
                Later(delegate
                {
                    find.Enabled = true;
                    address.Items.Clear();
                    foreach (string one in found) address.Items.Add(one);
                    if (found.Count > 0 && address.Text.Length == 0) address.Text = found[0];
                    if (transfer != null) return;
                    status.Text = found.Count == 0 ? "No handheld found. Type the address that it shows."
                        : found.Count == 1 ? "Found the handheld. Type its code." : "Found several handhelds: pick the address, and type its code.";
                });
            }) { IsBackground = true }.Start();
        }

        void Send()
        {
            List<Mod> ticked = new List<Mod>();
            foreach (Mod mod in mods.CheckedItems) ticked.Add(mod);
            if (ticked.Count == 0) { status.Text = "Tick at least one mod."; return; }
            if (Transfer.Normal(code.Text).Length == 0) { status.Text = "Type the code that the handheld shows."; return; }
            string to = address.Text, with = code.Text;
            Transfer sending = new Transfer();
            transfer = sending;
            Busy(true);
            int shown = -1;
            sending.Say = words => Later(delegate { status.Text = words; });
            sending.At = (done, total) =>
            {
                int now = total <= 0 ? 0 : (int)(done * 1000 / total);
                if (now == shown) return;
                shown = now;
                Later(delegate { progress.Value = Math.Max(0, Math.Min(1000, now)); });
            };
            new Thread(delegate()
            {
                string end;
                try
                {
                    bool all;
                    end = String.Join(" ", sending.Send(to, with, ticked, out all).ToArray());
                }
                catch (SendFailed e) { end = e.Message; }
                catch (Exception e) { end = "It couldn't be sent: " + e.Message; }
                Later(delegate
                {
                    transfer = null;
                    Busy(false);
                    status.Text = end;
                });
            }) { IsBackground = true }.Start();
        }

        void Busy(bool busy)
        {
            send.Text = busy ? "Cancel" : "Send";
            mods.Enabled = choose.Enabled = address.Enabled = code.Enabled = !busy;
            find.Enabled = !busy;
        }

        void Later(MethodInvoker what)
        {
            try { if (IsHandleCreated && !IsDisposed) BeginInvoke(what); }
            catch (InvalidOperationException) { } // (the window was closed meanwhile)
        }
    }
}
