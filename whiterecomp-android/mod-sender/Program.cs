// SPDX-License-Identifier: GPL-3.0-or-later
// WhiteRecomp Mod Sender: sends the Mods and the smaller cutscenes that Upstream's launcher finished on this PC to the WhiteRecomp App on a handheld, and
// makes the cutscenes that aren't finished (Making.cs). Without
// arguments it opens its window (Window.cs). With them it does the same without one, which the tests use:
//
//   --data FOLDER      the launcher's data folder, or the folder the launcher is in (else it is looked for)
//   --list             what is finished there
//   --find [ADDRESSES] the handhelds that are waiting on this PC's networks, or among these addresses
//   --to ADDRESS --code CODE [--mods textures,hd_models,sculpt]   sends, all finished ones without --mods
//   --cutscenes        with --list or --to: the finished cutscenes in place of the Mods. Only those of the voices that the handheld wants are sent
//   --game FOLDER      the game's folder (else the launcher's setting, or where Steam has it)
//   --files z016_us,z020_us   only those of these files of the game
//   --make             with --cutscenes --to: makes those that the handheld needs and that aren't finished, and sends each as it is ready. The
//                      line "stop" on its input stops it, as the window's button does
//   --quality good|smallest   in this quality (else in the one that the handheld wants, or Good where it leaves that open)
//   --anew             also those that are finished beside the game
//   --converter FILE, --ffmpeg FILE   the two programs for it (else they are looked for: Tools.cs)
//   --tools            with --cutscenes: where both are, or which is missing, as the window's page says it. It starts neither
//   --try              the same, and starts them to see whether they will do
//   --free BYTES       takes this for the space that this PC has (the tests)
//   --silence SECONDS  gives a handheld up that was silent this long (60 without it)
//   --again MS         with --make: finds a break after this long, and calls again after as long (5000 without it)
//
// Exit code 0: done, and every Mod sent was added. 1: not. 2: the arguments can't be read.
using System;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Text;
using System.Threading;
using System.Windows.Forms;

namespace ModSender
{
    static class Program
    {
        [STAThread]
        static int Main(string[] args)
        {
            string data = null, to = null, code = null, words = null, among = null, game = null, files = null, quality = null, converter = null, ffmpeg = null;
            int silence = 0, again = 0;
            long free = -1;
            bool list = false, find = false, cutscenes = false, make = false, anew = false, tools = false, tries = false;
            for (int i = 0; i < args.Length; i++)
            {
                if (args[i] == "--list") list = true;
                else if (args[i] == "--find")
                {
                    find = true;
                    if (i + 1 < args.Length && !args[i + 1].StartsWith("--")) among = args[++i];
                }
                else if (args[i] == "--cutscenes") cutscenes = true;
                else if (args[i] == "--make") make = true;
                else if (args[i] == "--anew") anew = true;
                else if (args[i] == "--tools") tools = true;
                else if (args[i] == "--try") tools = tries = true;
                else if (args[i] == "--quality" && i + 1 < args.Length && Quality.Of(args[i + 1]) != null) quality = args[++i];
                else if (args[i] == "--converter" && i + 1 < args.Length) converter = args[++i];
                else if (args[i] == "--ffmpeg" && i + 1 < args.Length) ffmpeg = args[++i];
                else if (args[i] == "--free" && i + 1 < args.Length && Int64.TryParse(args[i + 1], out free)) i++;
                else if (args[i] == "--game" && i + 1 < args.Length) game = args[++i];
                else if (args[i] == "--files" && i + 1 < args.Length) files = args[++i];
                else if (args[i] == "--data" && i + 1 < args.Length) data = args[++i];
                else if (args[i] == "--to" && i + 1 < args.Length) to = args[++i];
                else if (args[i] == "--code" && i + 1 < args.Length) code = args[++i];
                else if (args[i] == "--mods" && i + 1 < args.Length) words = args[++i];
                else if (args[i] == "--silence" && i + 1 < args.Length && Int32.TryParse(args[i + 1], out silence) && silence > 0) i++;
                else if (args[i] == "--again" && i + 1 < args.Length && Int32.TryParse(args[i + 1], out again) && again > 0) i++;
                else return Usage();
            }
            string folder = data != null ? Launcher.Resolve(data) : Launcher.Find();
            if (tools && !cutscenes || make && (!cutscenes || to == null)) return Usage();
            if (!list && !find && !tools && to == null)
            {
                if (code != null || words != null || cutscenes || game != null || files != null) return Usage();
                Workshop.Tidy();
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Application.Run(new Window(folder));
                return 0;
            }
            // (a window's program has no console of its own: what it writes goes where the caller sent its output)
            Console.SetOut(new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false)) { AutoFlush = true });
            if (find)
            {
                List<IPAddress> near = among == null ? Find.Neighbours() : new List<IPAddress>(Array.ConvertAll(among.Split(','), IPAddress.Parse));
                foreach (string found in Find.Waiting(near)) Console.WriteLine(found);
                return 0;
            }
            if (cutscenes)
            {
                game = game ?? Cutscenes.Game(folder);
                if (game == null || !Cutscenes.IsGame(game))
                {
                    Console.WriteLine("The game wasn't found: name its folder with --game.");
                    return 1;
                }
            }
            else if (folder == null)
            {
                Console.WriteLine("The launcher's folder wasn't found: name it with --data.");
                return 1;
            }
            if (tools)
            {
                Tools found = Tools.Look(folder, game, converter, ffmpeg);
                if (tries) found.Try();
                Console.WriteLine(found.Ready ? "Converter: " + found.Converter + "\nFFmpeg: " + found.Ffmpeg : found.Why);
                return found.Ready ? 0 : 1;
            }
            if (cutscenes) Workshop.Tidy();
            List<Mod> mods = !cutscenes ? Launcher.Mods(folder) : make ? Cutscenes.All(game) : Cutscenes.Finished(game);
            if (list)
            {
                foreach (Mod mod in mods) Console.WriteLine(mod.Word + "\t" + mod.Bytes + "\t" + mod.Files.Count + "\t" + mod);
                return 0;
            }
            if (code == null) return Usage();
            if (files != null) mods = mods.FindAll(file => Array.IndexOf(files.Split(','), file.Word) >= 0);
            if (words != null) mods = mods.FindAll(mod => Array.IndexOf(words.Split(','), mod.Word) >= 0);
            if (mods.Count == 0)
            {
                Console.WriteLine("Nothing to send there.");
                return 1;
            }
            if (make) return Make(Tools.Look(folder, game, converter, ffmpeg), mods, anew, Quality.Of(quality ?? ""), to, code, silence, again, free);
            Transfer transfer = new Transfer { Say = Console.WriteLine };
            if (silence > 0) transfer.SilenceSeconds = silence;
            try
            {
                bool all;
                if (cutscenes) foreach (string said in transfer.SendCutscenes(to, code, mods, out all)) Console.WriteLine(said);
                else transfer.Send(to, code, mods, out all);
                return all ? 0 : 1;
            }
            catch (SendFailed e)
            {
                Console.WriteLine(e.Message);
                return 1;
            }
        }

        static int Make(Tools tools, List<Mod> files, bool anew, Quality quality, string to, string code, int silence, int again, long free)
        {
            tools.Try();
            if (!tools.Ready)
            {
                Console.WriteLine(tools.Why);
                return 1;
            }
            if (anew) foreach (Mod file in files) file.Files.Clear();
            Making making = new Making(tools, files) { Say = (words, far) => Console.WriteLine(words + " " + far), Free = free, Picked = () => quality };
            making.Told = wanted => Console.WriteLine("Quality: " + (quality ?? wanted ?? Quality.Good).Label);
            if (silence > 0) making.SilenceSeconds = silence;
            if (again > 0) making.AgainMs = again;
            new Thread(delegate()
            {
                for (string line; (line = Console.In.ReadLine()) != null; ) if (line == "stop") making.Stop();
            }) { IsBackground = true }.Start();
            try
            {
                bool all;
                foreach (string said in making.Run(to, code, out all)) Console.WriteLine(said);
                return all ? 0 : 1;
            }
            catch (SendFailed e)
            {
                Console.WriteLine(e.Message);
                return 1;
            }
        }

        static int Usage()
        {
            Console.WriteLine("--data FOLDER [--cutscenes --game FOLDER]  --list | --find | --to ADDRESS --code CODE [--mods textures,hd_models,sculpt | --files z016_us --make --quality good|smallest]  | --cutscenes --tools");
            return 2;
        }
    }
}
