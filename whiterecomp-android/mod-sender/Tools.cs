// SPDX-License-Identifier: GPL-3.0-or-later
// What makes a cutscene smaller on this PC: two programs that the Player has, neither of which comes with this one. Upstream's converter
// (bink2mp4.exe), which decodes with the DLL of the Player's own game, and FFmpeg. WhiteRecomp for Windows unpacks both into its data folder
// at its first Convert Movies. Here they are found, and
// tried once the Player has pressed Start (Tools), given a folder of this program's own to write in (Workshop), and run so
// that the PC stays usable and nothing of them outlives this program (Job).
using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;

namespace ModSender
{
    /// How small: the App's word for it (its SmallerLevel.java), and what the converter is told, which looks like the handheld's own (the
    /// owner's choice from ticket 81's clips).
    sealed class Quality
    {
        public readonly string Word, Label;
        public readonly int Crf;
        public static readonly Quality Good = new Quality("good", "Good", 20), Smallest = new Quality("smallest", "Smallest", 25);

        Quality(string word, string label, int crf)
        {
            Word = word;
            Label = label;
            Crf = crf;
        }

        /// The one of that word; null for another, such as "any", with which the handheld leaves it to this program.
        public static Quality Of(string word)
        {
            return word == Good.Word ? Good : word == Smallest.Word ? Smallest : null;
        }
    }

    sealed class Tools
    {
        const string Program = "bink2mp4.exe";
        /// (null: there is none that will do, and the reason stands beside it)
        public string Converter, Ffmpeg, Dll;
        public string NoConverter = "", NoFfmpeg = "", NoDll = "";

        public bool Ready
        {
            get { return Converter != null && Ffmpeg != null && Dll != null; }
        }

        /// Why it can't be done, in sentences; empty when it can.
        public string Why
        {
            get { return String.Join(" ", new List<string> { NoConverter, NoFfmpeg, NoDll }.FindAll(why => why.Length > 0).ToArray()); }
        }

        List<string> ffmpegs; // (all that may do, the first one first)

        /// Looks where both are, and starts neither. The converter lies in the launcher's data folder (its movies.odin). FFmpeg is the
        /// launcher's own there too, else one that Windows finds, or where the launcher looks for others (its deps.odin).
        ///
        /// data: the launcher's data folder, or null. converter, ffmpeg: what was picked by hand, or null
        public static Tools Look(string data, string game, string converter, string ffmpeg)
        {
            Tools tools = new Tools();
            string dll = Path.Combine(game, "white_data", "prog", "win", "bin", "bink2w32.dll");
            if (!File.Exists(dll)) tools.NoDll = "The game's folder has no bink2w32.dll, which reads its cutscenes. Have Steam verify the game's files.";
            else if (!Readable(dll)) tools.NoDll = "The converter can't read the letters in the name of the game's folder.";
            else tools.Dll = dll;
            string found = converter ?? (data == null ? null : Path.Combine(data, "tools", Program));
            if (found != null && File.Exists(found)) tools.Converter = found;
            else tools.NoConverter = "The converter of WhiteRecomp for Windows wasn't found.";
            tools.ffmpegs = ffmpeg == null ? Ffmpegs(data) : File.Exists(ffmpeg) ? new List<string> { ffmpeg } : new List<string>();
            if (tools.ffmpegs.Count > 0) tools.Ffmpeg = tools.ffmpegs[0];
            else tools.NoFfmpeg = "FFmpeg wasn't found.";
            return tools;
        }

        /// Starts what was found, which takes a moment and is only done once the Player has pressed Start: the first FFmpeg that has what is
        /// needed is taken, and the converter has to know what it will be told.
        public void Try()
        {
            Ffmpeg = null;
            for (int i = 0; i < ffmpegs.Count && Ffmpeg == null; i++)
            {
                string why = TryFfmpeg(ffmpegs[i]);
                if (why == null) Ffmpeg = ffmpegs[i];
                else if (i == 0) NoFfmpeg = why; // (of the one that comes first: the launcher's own, or the picked one)
            }
            if (Ffmpeg != null) NoFfmpeg = "";
            if (Converter == null || Dll == null) return;
            NoConverter = TryConverter(Converter, Dll, Ffmpeg ?? Path.Combine(Path.GetDirectoryName(Path.GetFullPath(Converter)), "ffmpeg.exe")) ?? "";
            if (NoConverter.Length > 0) Converter = null;
        }

        static List<string> Ffmpegs(string data)
        {
            List<string> all = new List<string>();
            if (data != null && File.Exists(Path.Combine(data, "tools", "ffmpeg.exe"))) all.Add(Path.Combine(data, "tools", "ffmpeg.exe"));
            Action<string, string> add = (folder, name) =>
            {
                try
                {
                    string path = Path.Combine(folder.Trim().Trim('"'), name);
                    if (Path.IsPathRooted(path) && Launcher.OnThisPc(path) && File.Exists(path) && !all.Contains(path)) all.Add(path);
                }
                catch (ArgumentException) { } // (an entry of PATH that is no path)
            };
            foreach (string folder in (Environment.GetEnvironmentVariable("PATH") ?? "").Split(';')) add(folder, "ffmpeg.exe");
            string winget = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Microsoft", "WinGet");
            add(Path.Combine(winget, "Links"), "ffmpeg.exe");
            add(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "chocolatey", "bin"), "ffmpeg.exe");
            add(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), "scoop", "shims"), "ffmpeg.exe");
            try
            {
                string packages = Path.Combine(winget, "Packages");
                if (Directory.Exists(packages))
                {
                    foreach (string package in Directory.GetDirectories(packages, "Gyan.FFmpeg*"))
                    foreach (string version in Directory.GetDirectories(package)) add(Path.Combine(version, "bin"), "ffmpeg.exe");
                }
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
            return all;
        }

        /// Whether it has what the converter asks of it: null, or what is wrong.
        static string TryFfmpeg(string path)
        {
            string encoders, filters = "";
            string why = Ask(path, "-hide_banner -encoders", "This FFmpeg", out encoders);
            why = why ?? Ask(path, "-hide_banner -filters", "This FFmpeg", out filters);
            if (why != null) return why;
            List<string> lacks = new List<string>();
            foreach (string encoder in new string[] { "libx264", "aac" }) if (!Has(encoders, encoder)) lacks.Add(encoder);
            foreach (string filter in new string[] { "join", "scale", "crop" }) if (!Has(filters, filter)) lacks.Add(filter);
            return lacks.Count == 0 ? null : "This FFmpeg can't make them, it lacks " + String.Join(" and ", lacks.ToArray()) + ": " + path;
        }

        /// (" V....D libx264    libx264 H.264 / AVC ...", " .. join    N->A    Join multiple ...")
        static bool Has(string list, string name)
        {
            return Regex.IsMatch(list, "^\\s*\\S+\\s+" + name + "\\s", RegexOptions.Multiline);
        }

        /// The converter with all that it will be told and nothing to do: it says so, or that it doesn't know an option.
        static string TryConverter(string path, string dll, string ffmpeg)
        {
            string said;
            string why = Ask(path, Options(dll, ffmpeg, 1, Quality.Good.Crf) + " list NUL", "This converter", out said);
            if (why == null && said.IndexOf(" streams converted", StringComparison.Ordinal) >= 0) return null;
            return said.Length == 0 && why != null ? why
                : "This converter is of a version of WhiteRecomp for Windows that this program doesn't know (" + Last(said) + "): " + path;
        }

        static string Options(string dll, string ffmpeg, int threads, int crf)
        {
            return "--dll \"" + dll + "\" --ffmpeg \"" + ffmpeg + "\" --threads " + threads + " --crf " + crf;
        }

        /// Runs it for a moment and gives what it said. Null, or why that didn't work.
        static string Ask(string path, string arguments, string called, out string said)
        {
            StringBuilder all = new StringBuilder();
            said = "";
            try
            {
                using (Job job = new Job())
                using (Process process = job.Start(path, arguments, Path.GetTempPath()))
                {
                    Thread one = Read(process.StandardOutput, line => { lock (all) all.Append(line).Append('\n'); });
                    Thread two = Read(process.StandardError, line => { lock (all) all.Append(line).Append('\n'); });
                    bool ended = process.WaitForExit(60000);
                    if (!ended) job.End();
                    one.Join(5000);
                    two.Join(5000);
                    lock (all) said = all.ToString();
                    if (!ended) return called + " doesn't end: " + path;
                    return process.ExitCode == 0 ? null : called + " stopped at once (" + process.ExitCode + "): " + path;
                }
            }
            catch (Win32Exception e) { return Blocked(called, path, e); }
        }

        static string Blocked(string called, string path, Win32Exception e)
        {
            return called + " can't be started (" + e.Message.TrimEnd('.') + "). A security program may have blocked it: " + path;
        }

        static string Last(string said)
        {
            string[] lines = said.Split(new char[] { '\n' }, StringSplitOptions.RemoveEmptyEntries);
            return lines.Length == 0 ? "it said nothing" : lines[lines.Length - 1].Trim();
        }

        /// Gives each line, also one that ends in a bare return: so the converter says how far it is.
        static Thread Read(StreamReader from, Action<string> line)
        {
            Thread reading = new Thread(delegate()
            {
                StringBuilder now = new StringBuilder();
                try
                {
                    for (int c; (c = from.Read()) >= 0; )
                    {
                        if (c != '\r' && c != '\n') { now.Append((char)c); continue; }
                        if (now.Length > 0) line(now.ToString());
                        now.Length = 0;
                    }
                    if (now.Length > 0) line(now.ToString());
                }
                catch (IOException) { }
                catch (ObjectDisposedException) { }
            }) { IsBackground = true };
            reading.Start();
            return reading;
        }

        /// The converter reads names in the old way, in the letters of this Windows' own language alone.
        static bool Readable(string path)
        {
            return Encoding.Default.GetString(Encoding.Default.GetBytes(path)) == path;
        }

        const int StillMinutes = 10;

        /// Makes one cutscene, into the workshop under its own name. at: how many of its pictures are done. Null, or why there is none;
        /// null as well after stopped said so.
        public string Make(Workshop into, ModFile scene, Quality quality, Action<long> at, Func<bool> stopped)
        {
            // (its command "list" takes a file with a line for each: the game's file, the place in it, the MP4. "convert" makes all of a file)
            File.WriteAllText(Path.Combine(into.Folder, "one.txt"), scene.Path + "\t" + scene.Place + "\t" + scene.Name + "\r\n", Encoding.Default);
            string last = "";
            int code;
            using (Job job = new Job())
            {
                try
                {
                    using (Process process = job.Start(Converter, Options(Dll, Ffmpeg, job.Processors, quality.Crf) + " list one.txt", into.Folder))
                    {
                        Stopwatch still = Stopwatch.StartNew();
                        Action<string> heard = line =>
                        {
                            lock (still) still.Restart();
                            Match frame = Regex.Match(line, "^\\s*frame (\\d+) / \\d+");
                            if (frame.Success) at(Int64.Parse(frame.Groups[1].Value));
                            else if (line.IndexOf(" streams converted", StringComparison.Ordinal) < 0) last = line.Trim();
                        };
                        Thread one = Read(process.StandardOutput, heard), two = Read(process.StandardError, heard);
                        while (!process.WaitForExit(200))
                        {
                            bool stands;
                            lock (still) stands = still.Elapsed.TotalMinutes > StillMinutes;
                            if (!stopped() && !stands) continue;
                            job.End();
                            process.WaitForExit(5000);
                            if (stands) return "the converter stood still";
                            return null;
                        }
                        one.Join(5000);
                        two.Join(5000);
                        code = process.ExitCode;
                    }
                }
                catch (Win32Exception e) { return Blocked("the converter", Converter, e); }
            }
            string made = Path.Combine(into.Folder, scene.Name);
            if (code == 0 && File.Exists(made)) return Mp4.Whole(made, scene.Frames) ? null : "what the converter made isn't whole";
            last = last.Replace("bink2mp4: ", "").Replace(scene.Path, Path.GetFileName(scene.Path));
            return "the converter made nothing" + (last.Length == 0 ? "" : " (" + last + ")");
        }
    }

    /// The folder this program makes cutscenes in, among Windows' temporary ones: the only place it writes to. One run of the program has it
    /// at a time, and it is gone when that is over; what a run left that was ended goes with the next start.
    sealed class Workshop : IDisposable
    {
        public readonly string Folder;
        readonly FileStream mine;

        static string Place
        {
            get { return Path.Combine(Path.GetTempPath(), "WhiteRecompModSender"); }
        }

        public Workshop()
        {
            Folder = Place;
            // (what lies in it is deleted, and must not be another folder's)
            if (Directory.Exists(Folder) && (File.GetAttributes(Folder) & FileAttributes.ReparsePoint) != 0)
            {
                throw new SendFailed(Folder + " is a link to another folder. Delete that link, then start again.");
            }
            try
            {
                Directory.CreateDirectory(Folder);
                mine = new FileStream(Path.Combine(Folder, "in-use"), FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None, 1, FileOptions.DeleteOnClose);
            }
            catch (IOException) { throw new SendFailed("This program makes cutscenes in another window already, or can't write to " + Folder + "."); }
            catch (UnauthorizedAccessException) { throw new SendFailed("This program can't write to " + Folder + "."); }
            Clear("");
        }

        /// What an earlier run left there, if none uses it now.
        public static void Tidy()
        {
            if (!Directory.Exists(Place)) return;
            try { new Workshop().Dispose(); }
            catch (SendFailed) { }
        }

        /// The files whose names begin so. (Windows holds a file for a moment after the program that wrote it was ended)
        public void Clear(string begins)
        {
            Stopwatch tries = Stopwatch.StartNew();
            foreach (string file in Directory.GetFiles(Folder))
            {
                string name = Path.GetFileName(file);
                if (name == "in-use" || !name.StartsWith(begins, StringComparison.Ordinal)) continue;
                while (true)
                {
                    try { File.Delete(file); break; }
                    catch (IOException) { }
                    catch (UnauthorizedAccessException) { }
                    if (tries.ElapsedMilliseconds > 5000) break;
                    Thread.Sleep(50);
                }
            }
        }

        public void Dispose()
        {
            Clear("");
            mine.Dispose();
            try { Directory.Delete(Folder); }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
    }

    /// Programs that end with this one, however it ends, with all that they start; that run behind what the Player does; and that leave one
    /// core of the PC alone. (A core has two of Windows' processors at most, side by side)
    sealed class Job : IDisposable
    {
        [StructLayout(LayoutKind.Sequential)]
        struct Limits
        {
            public long ProcessTime, JobTime;
            public uint Flags;
            public UIntPtr LeastMemory, MostMemory;
            public uint Processes;
            public UIntPtr Processors;
            public uint Priority, Scheduling;
            public ulong Reads, Writes, Others, ReadBytes, WrittenBytes, OtherBytes;
            public UIntPtr ProcessMemory, JobMemory, PeakProcessMemory, PeakJobMemory;
        }

        const uint WithProcessors = 0x10, WithPriority = 0x20, EndOnClose = 0x2000, BelowNormal = 0x4000;
        const int ExtendedLimits = 9;

        [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
        static extern IntPtr CreateJobObject(IntPtr security, string name);
        [DllImport("kernel32.dll", SetLastError = true)]
        static extern bool SetInformationJobObject(IntPtr job, int kind, ref Limits limits, int size);
        [DllImport("kernel32.dll", SetLastError = true)]
        static extern bool AssignProcessToJobObject(IntPtr job, IntPtr process);
        [DllImport("kernel32.dll", SetLastError = true)]
        static extern bool TerminateJobObject(IntPtr job, uint code);
        [DllImport("kernel32.dll")]
        static extern bool CloseHandle(IntPtr handle);

        /// How many of Windows' processors they have.
        public readonly int Processors;
        IntPtr job;

        public Job()
        {
            ulong own;
            using (Process me = Process.GetCurrentProcess()) own = (ulong)me.ProcessorAffinity.ToInt64();
            int count = 0;
            for (ulong left = own; left != 0; left &= left - 1) count++;
            for (int leave = count >= 4 ? 2 : count - 1; leave > 0; leave--, count--) own &= own - 1; // (the lowest one)
            Processors = count;
            Limits limits = new Limits { Flags = WithProcessors | WithPriority | EndOnClose, Processors = new UIntPtr(own), Priority = BelowNormal };
            job = CreateJobObject(IntPtr.Zero, null);
            if (job == IntPtr.Zero || !SetInformationJobObject(job, ExtendedLimits, ref limits, Marshal.SizeOf(limits))) throw new Win32Exception();
        }

        /// Without a window, with nothing to read, and its words to be read here.
        public Process Start(string program, string arguments, string folder)
        {
            Process process = Process.Start(new ProcessStartInfo(program, arguments)
            {
                WorkingDirectory = folder, UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true, RedirectStandardError = true,
                RedirectStandardInput = true
            });
            process.StandardInput.Close();
            if (AssignProcessToJobObject(job, process.Handle) || process.HasExited) return process;
            int error = Marshal.GetLastWin32Error();
            process.Kill();
            throw new Win32Exception(error);
        }

        public void End()
        {
            TerminateJobObject(job, 1);
        }

        public void Dispose()
        {
            if (job != IntPtr.Zero) CloseHandle(job);
            job = IntPtr.Zero;
        }
    }
}
