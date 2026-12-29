// SPDX-License-Identifier: GPL-3.0-or-later
// For PcMakesCutscenesTest: stands in for Upstream's converter (bink2mp4.exe) and, under the name ffmpeg.exe, for FFmpeg. What it says and
// which files it writes when are those of the converter that came with v0.0.44, and of FFmpeg 8.1.2, seen on 2026-12-29. The folder that
// STAND_IN names says what it does: "started.txt" gets a line whenever it is started, "mp4s" has what it "makes", "log.txt" gets how it was called, and while "hold" is there it goes on working.
using System;
using System.Diagnostics;
using System.IO;
using System.Text;
using System.Threading;

static class StandIn
{
    static readonly string Told = Environment.GetEnvironmentVariable("STAND_IN");

    static int Main(string[] args)
    {
        File.AppendAllText(Path.Combine(Told, "started.txt"), Process.GetCurrentProcess().MainModule.FileName + "\n");
        return Path.GetFileName(Process.GetCurrentProcess().MainModule.FileName) == "ffmpeg.exe" ? Ffmpeg(args) : Converter(args);
    }

    static int Ffmpeg(string[] args)
    {
        bool lacks = File.Exists(Path.Combine(Told, "no-x264"));
        if (args[1] == "-encoders") Console.WriteLine("Encoders:\n V..... = Video\n ------\n" + (lacks ? "" : " V....D libx264              libx264 H.264 / AVC / MPEG-4 AVC / MPEG-4 part 10 (codec h264)\n")
            + " A....D aac                  AAC (Advanced Audio Coding)");
        if (args[1] == "-filters") Console.WriteLine("Filters:\n .. join              N->A       Join multiple audio streams into multi-channel output.\n .. crop              V->V       Crop the input video.\n"
            + " .. scale             V->V       Scale the input video size and/or convert the image format.");
        return 0;
    }

    static int Converter(string[] args)
    {
        string dll = null, crf = null, threads = null;
        int i = 0;
        for (; i < args.Length && args[i].StartsWith("--"); i += 2)
        {
            if (args[i] == "--dll") dll = args[i + 1];
            else if (args[i] == "--threads") threads = args[i + 1];
            else if (args[i] == "--crf" && !File.Exists(Path.Combine(Told, "another-version"))) crf = args[i + 1];
            else if (args[i] != "--ffmpeg") { Console.Error.WriteLine("bink2mp4: unknown option " + args[i]); return 1; }
        }
        if (i + 2 != args.Length || args[i] != "list")
        {
            Console.Error.WriteLine("usage: bink2mp4 [options] (probe FILE.wmp | convert FILE.wmp OUT.mp4 | all MOVIEDIR OUTDIR | list LIST.txt)");
            return 2;
        }
        int made = 0;
        foreach (string line in args[i + 1] == "NUL" ? new string[0] : File.ReadAllLines(args[i + 1], Encoding.Default))
        {
            string[] words = line.Split('\t');
            string from = words[0], to = words[2], given = Path.Combine(Told, "mp4s", to);
            Process me = Process.GetCurrentProcess();
            File.AppendAllText(Path.Combine(Told, "log.txt"), to + " place=" + words[1] + " crf=" + crf + " threads=" + threads + " priority=" + me.PriorityClass + " processors="
                + me.ProcessorAffinity.ToInt64() + " id=" + me.Id + " in=" + Environment.CurrentDirectory + "\n");
            if (!File.Exists(from) || !File.Exists(given)) { Console.WriteLine("bink2mp4: " + from + ": no movie at " + words[1]); continue; }
            using (FileStream reads = new FileStream(from, FileMode.Open, FileAccess.Read, FileShare.Read)) reads.ReadByte();
            Console.WriteLine(from + ": 1280x736 (out 1280x720), 848 frames at 29.970 fps, 4 audio tracks -> " + to);
            using (FileStream video = new FileStream(to + ".video.tmp.mp4", FileMode.Create))
            using (FileStream track = new FileStream(to + ".track0.tmp.pcm", FileMode.Create))
            {
                video.Write(new byte[5000], 0, 5000);
                track.Write(new byte[5000], 0, 5000);
                Console.Error.Write("\r  frame 300 / 848 (149.9 fps)");
                while (File.Exists(Path.Combine(Told, "hold"))) Thread.Sleep(20);
            }
            if (File.Exists(Path.Combine(Told, "fails-once")))
            {
                File.Delete(Path.Combine(Told, "fails-once"));
                Console.Error.WriteLine("bink2mp4: " + from + ": cannot cut a track to the others' length");
                return 1;
            }
            Console.WriteLine("  track 0: 2 ch, 28.29 s of audio (video 28.29 s)");
            File.Copy(given, to);
            File.Delete(to + ".video.tmp.mp4");
            File.Delete(to + ".track0.tmp.pcm");
            Console.WriteLine("  done in 7 s");
            made++;
        }
        Console.WriteLine("bink2mp4: " + made + " streams converted, 0 already there");
        return 0;
    }
}
