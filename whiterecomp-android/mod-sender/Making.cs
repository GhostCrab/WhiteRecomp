// SPDX-License-Identifier: GPL-3.0-or-later
// Makes the cutscenes that the handheld still needs and sends each as it is ready: one is made (Tools.cs) while the one before it is sent
// (Send.cs). What WhiteRecomp for Windows has finished beside the game goes first. Each that was made here lies in the workshop until the
// App has said that it is in its place there, and no more than two do. A connection that breaks off is made again, over and over. The App
// says each time what it needs, so nothing that has arrived is made or sent a second time.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;

namespace ModSender
{
    /// One cutscene that the handheld needs.
    sealed class Piece
    {
        public enum State { Waiting, Working, Ready, There, Failed }

        public Mod File;
        public ModFile Scene; // (in the game's own file)
        public ModFile Mp4; // (null until it is made)
        public string Word; // (for the App: of its quality)
        public bool Mine; // (made here: the MP4 is deleted once it isn't needed)
        public State Is;
        public string Why;

        public override string ToString()
        {
            return File.Label + (File.Scenes.Count == 1 ? "" : ", cutscene " + (File.Scenes.IndexOf(Scene) + 1) + " of " + File.Scenes.Count);
        }
    }

    sealed class Making
    {
        const long Margin = 200000000;
        const int MostReady = 2;

        /// What goes on, and how far it is in words.
        public Action<string, string> Say = delegate { };
        /// The same as a part of all.
        public Action<long, long> At = delegate { };
        /// The quality that the handheld wants; null when it leaves that to this program.
        public Action<Quality> Told = delegate { };
        /// The one to make the next cutscene in; null for the handheld's.
        public Func<Quality> Picked = () => null;
        public int SilenceSeconds = 60;
        /// How long it waits before it calls again, and how often it sees whether the connection is still there.
        public int AgainMs = 5000;
        /// (the tests say how much space there is)
        public long Free = -1;

        readonly Tools tools;
        List<Mod> files; // (once the App has said for which voices: those alone)
        int all; // (the cutscenes in them)
        readonly object gate = new object(); // (guards what follows)
        readonly List<Piece> pieces = new List<Piece>(); // (in the order in which they are made)
        Workshop workshop;
        Transfer transfer;
        Quality wanted;
        bool told, stopped, lost;
        string ends, handheldWaits = "", said = "";
        int needed, foreign;
        long pictures, made; // (of the one that is made now, and of those before it)
        readonly Stopwatch makes = new Stopwatch(); // (runs while one is made)

        /// files: the game's (Cutscenes.All), with the finished cutscenes that are to go as they are; the others are made
        public Making(Tools tools, List<Mod> files)
        {
            this.tools = tools;
            this.files = files;
        }

        /// From any thread. What is on its way ends at once.
        public void Stop()
        {
            Transfer open;
            lock (gate)
            {
                stopped = true;
                open = transfer;
                Monitor.PulseAll(gate);
            }
            if (open != null) open.Cancel();
        }

        /// All of it, until nothing is left that can be made or sent. Gives what is to be told at the end, and whether everything went;
        /// throws SendFailed when something ended it.
        public List<string> Run(string address, string code, out bool whole)
        {
            using (workshop = new Workshop())
            {
                Thread maker = new Thread(Make) { IsBackground = true };
                maker.Start();
                try
                {
                    while (!Sent(address, code)) lock (gate) if (!stopped) Monitor.Wait(gate, AgainMs);
                }
                catch (SendFailed e)
                {
                    lock (gate)
                    {
                        string far = told ? Far(false) + ". " : "";
                        if (stopped) throw new SendFailed("Stopped. " + far + "Press Start, and it goes on from there.");
                        if (told && e is WrongCode) throw new SendFailed("The handheld shows another code now. " + far + "Type the new one and press Start, and it goes on from there.");
                        throw new SendFailed(e.Message + (told ? " " + far.TrimEnd() : ""));
                    }
                }
                finally
                {
                    lock (gate)
                    {
                        stopped = true;
                        Monitor.PulseAll(gate);
                    }
                    maker.Join();
                    KeepAwake(false);
                }
            }
            List<string> words = new List<string> { Far(false) + "." };
            if (foreign > 0) words.Add("Not sent: " + foreign + " that are of another edition of the game than the one on the handheld.");
            List<Piece> failed = pieces.FindAll(piece => piece.Is == Piece.State.Failed);
            foreach (Piece piece in failed.GetRange(0, Math.Min(failed.Count, 5))) words.Add("Left out: " + piece + " (" + piece.Why + ").");
            if (failed.Count > 5) words.Add("Left out too: " + (failed.Count - 5) + " more.");
            whole = foreign == 0 && failed.Count == 0;
            return words;
        }

        /// One connection, from its beginning to its end. False when it broke off and is to be made again.
        bool Sent(string address, string code)
        {
            Transfer open = new Transfer { SilenceSeconds = SilenceSeconds, BeatMs = AgainMs };
            open.Say = delegate
            {
                lock (gate) handheldWaits = open.WaitsFor;
                Show();
            };
            lock (gate)
            {
                if (stopped) throw new SendFailed("");
                transfer = open;
            }
            if (!told) Say("Connecting...", "");
            try
            {
                open.SendCutscenes(address, code, this);
                return true;
            }
            catch (BrokeOff)
            {
                lock (gate)
                {
                    if (!told) throw; // (it never came to anything: the Player is told at once)
                    if (stopped) throw new SendFailed("");
                    lost = true;
                }
                KeepAwake(false); // (a handheld that never comes back mustn't keep the PC on)
                Show();
                return false;
            }
        }

        // ---- for the connection (Send.cs)

        /// The App has said what it needs, as "NAME PLACE PICTURES", in which quality, and for which voices.
        public void Needs(ICollection<string> needs, string quality, ICollection<string> voices)
        {
            lock (gate)
            {
                lost = false;
                handheldWaits = "";
                wanted = Quality.Of(quality);
                if (!told) Begin(needs, voices);
                foreach (Piece piece in pieces)
                {
                    bool there = !needs.Contains(Line(piece.Scene));
                    if (there && piece.Is != Piece.State.Working) Over(piece, Piece.State.There, null); // (its answer was lost with the connection)
                    if (!there && piece.Is == Piece.State.There) piece.Is = piece.Mp4 != null && !piece.Mine ? Piece.State.Ready : Piece.State.Waiting; // (deleted there meanwhile)
                }
                told = true;
                Monitor.PulseAll(gate);
            }
            KeepAwake(true);
            Told(wanted);
            Show();
        }

        /// That nothing of what was picked is for the voices that the App wants.
        public static string NoneFor(ICollection<string> voices)
        {
            return "The handheld wants the cutscenes with " + (voices.Count == 0 ? "English" : String.Join(" and ", new List<string>(voices).ToArray())) + " voices, and there are none here to send.";
        }

        static string Line(ModFile scene)
        {
            return scene.Name + " " + scene.Place + " " + scene.Frames;
        }

        void Begin(ICollection<string> needs, ICollection<string> voices)
        {
            files = Cutscenes.For(files, voices);
            all = 0;
            foreach (Mod file in files) all += file.Scenes.Count;
            if (all == 0) throw new SendFailed(NoneFor(voices));
            HashSet<string> names = new HashSet<string>();
            foreach (string need in needs) names.Add(need.Substring(0, need.IndexOf(' ') < 0 ? need.Length : need.IndexOf(' ')));
            List<Piece> toMake = new List<Piece>();
            long most = 0;
            foreach (Mod file in files)
            {
                foreach (ModFile scene in file.Scenes)
                {
                    if (!needs.Contains(Line(scene)))
                    {
                        if (names.Contains(scene.Name)) foreign++;
                        continue;
                    }
                    ModFile finished = file.Files.Find(mp4 => mp4.Name == scene.Name);
                    Piece piece = new Piece { File = file, Scene = scene, Mp4 = finished, Word = "found", Is = finished != null ? Piece.State.Ready : Piece.State.Waiting };
                    if (finished == null && scene.Size == 0)
                    {
                        piece.Is = Piece.State.Failed;
                        piece.Why = "its original isn\u2019t on this PC any more";
                    }
                    if (piece.Is == Piece.State.Waiting) most = Math.Max(most, Room(scene));
                    (finished != null ? pieces : toMake).Add(piece);
                }
            }
            pieces.AddRange(toMake);
            needed = pieces.Count;
            string none = NoRoom(most);
            if (none != null) throw new SendFailed(none);
        }

        /// The next one to send, which is left alone until Answered; waits a moment for it. Null: none is ready.
        public Piece Next()
        {
            lock (gate)
            {
                Piece ready = pieces.Find(piece => piece.Is == Piece.State.Ready);
                if (ready == null && !Finished) Monitor.Wait(gate, 1000);
                if (ends != null) throw new SendFailed(ends);
                return ready;
            }
        }

        public bool Finished
        {
            get { lock (gate) return !pieces.Exists(piece => piece.Is < Piece.State.There); }
        }

        /// What the App said of one. why: null when it is in its place there
        public void Answered(Piece piece, string why)
        {
            lock (gate) Over(piece, why == null ? Piece.State.There : Piece.State.Failed, why == null ? null : "the handheld didn\u2019t take it: " + why);
            Show();
        }

        void Over(Piece piece, Piece.State state, string why)
        {
            piece.Is = state;
            piece.Why = why;
            if (piece.Mine) workshop.Clear(piece.Scene.Name);
            if (piece.Mine) piece.Mp4 = null;
            piece.Mine = false;
            Monitor.PulseAll(gate);
        }

        // ---- making

        /// Its thread. What nobody expected ends the work with a word: uncaught, it would end the whole program without one.
        void Make()
        {
            try { MakeAll(); }
            catch (Exception e)
            {
                lock (gate)
                {
                    ends = "Making the cutscenes failed: " + e.Message.TrimEnd('.') + ". Press Start, and it goes on from there.";
                    Monitor.PulseAll(gate);
                }
            }
        }

        void MakeAll()
        {
            while (true)
            {
                Piece next;
                Quality quality;
                lock (gate)
                {
                    while (true)
                    {
                        if (stopped || ends != null) return;
                        next = pieces.FindAll(piece => piece.Mine).Count < MostReady ? pieces.Find(piece => piece.Is == Piece.State.Waiting) : null;
                        if (next != null)
                        {
                            string none = NoRoom(Room(next.Scene));
                            if (none == null) break;
                            if (!pieces.Exists(piece => piece.Mine)) ends = none; // (else one that goes gives its space back)
                        }
                        Monitor.Wait(gate, 1000);
                    }
                    next.Is = Piece.State.Working;
                    quality = Picked() ?? wanted ?? Quality.Good;
                    pictures = 0;
                    makes.Start();
                }
                Show();
                string why = null;
                // (twice: another program that looks at a file as it is written, such as a virus scanner, makes the converter fail now and then)
                for (int tries = 0; tries < 2 && !stopped && (tries == 0 || why != null); tries++)
                try
                {
                    if (tries > 0) workshop.Clear(next.Scene.Name);
                    why = tools.Make(workshop, next.Scene, quality, done =>
                    {
                        lock (gate) pictures = done;
                        Show();
                    }, () => stopped);
                }
                catch (IOException e) { why = e.Message.TrimEnd('.'); }
                catch (UnauthorizedAccessException e) { why = e.Message.TrimEnd('.'); }
                lock (gate)
                {
                    makes.Stop();
                    pictures = 0;
                    if (stopped) return;
                    made += next.Scene.Frames;
                    if (why != null)
                    {
                        workshop.Clear(next.Scene.Name);
                        Over(next, Piece.State.Failed, why);
                    }
                    else
                    {
                        string mp4 = Path.Combine(workshop.Folder, next.Scene.Name);
                        next.Mp4 = new ModFile { Name = next.Scene.Name, Path = mp4, Size = new FileInfo(mp4).Length, Place = next.Scene.Place, Frames = next.Scene.Frames };
                        next.Word = quality.Word;
                        next.Mine = true;
                        next.Is = Piece.State.Ready;
                        Monitor.PulseAll(gate);
                    }
                }
                Show();
            }
        }

        /// More than one ever took while it is made: its picture twice, and its sound as it is.
        static long Room(ModFile scene)
        {
            return 2 * scene.Size + Margin;
        }

        /// Null, or that there is less space than that where they are made.
        string NoRoom(long needs)
        {
            string drive = Path.GetPathRoot(workshop.Folder);
            long free = Free;
            try { if (free < 0) free = new DriveInfo(drive).AvailableFreeSpace; }
            catch (ArgumentException) { return null; } // (a network's folder: nobody says)
            catch (IOException) { return null; }
            return free >= needs ? null : "Not enough space on this PC: making the next cutscene takes " + Launcher.Size(needs) + " for a while, and " + drive + " has " + Launcher.Size(free) + " free.";
        }

        // ---- how far it is

        /// "41 of 106 cutscenes are on the handheld", with the time that making the others takes at the pace so far.
        string Far(bool withTime)
        {
            int there = all - foreign - needed + pieces.FindAll(piece => piece.Is == Piece.State.There).Count;
            string far = there + " of " + all + " cutscenes are on the handheld";
            double left = 0, done = made + pictures;
            foreach (Piece piece in pieces) if (piece.Is == Piece.State.Waiting || piece.Is == Piece.State.Working) left += piece.Scene.Frames;
            left -= pictures;
            if (!withTime || done <= 0 || left <= 0) return far;
            int minutes = (int)Math.Ceiling(left / done * makes.Elapsed.TotalMinutes);
            return far + ". " + (minutes <= 1 ? "About a minute" : minutes < 100 ? "About " + minutes + " minutes" : "About " + Math.Round(minutes / 60.0) + " hours") + " left";
        }

        void Show()
        {
            string words, far;
            long done = 0, total = 0;
            bool changed;
            lock (gate)
            {
                if (!told || stopped) return;
                Piece working = pieces.Find(piece => piece.Is == Piece.State.Working);
                words = lost ? "The handheld doesn\u2019t answer. Open \"Receive from a PC\" there: it goes on by itself."
                    : handheldWaits.Length > 0 ? "The handheld waits: " + handheldWaits + "."
                    : working != null ? "Making " + working + ", smaller..."
                    : Finished ? "Finishing..." : "Sending...";
                far = Far(true) + ".";
                foreach (Piece piece in pieces)
                {
                    total += piece.Scene.Frames;
                    if (piece.Is != Piece.State.Waiting && piece.Is != Piece.State.Working) done += piece.Scene.Frames;
                }
                done += pictures;
                changed = words + far != said;
                said = words + far;
            }
            At(done, total);
            if (changed) Say(words, far);
        }

        [DllImport("kernel32.dll")]
        static extern uint SetThreadExecutionState(uint state);

        /// The PC doesn't go to sleep by itself meanwhile. (Called on the thread that Run runs on, which it holds for)
        static void KeepAwake(bool on)
        {
            SetThreadExecutionState(on ? 0x80000001 : 0x80000000);
        }
    }
}
