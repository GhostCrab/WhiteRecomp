// SPDX-License-Identifier: GPL-3.0-or-later
// WhiteRecomp Mod Sender: sends the Mods and the smaller cutscenes that Upstream's launcher finished on this PC to the WhiteRecomp App on a handheld. Without
// arguments it opens its window (Window.cs). With them it does the same without one, which the tests use:
//
//   --data FOLDER      the launcher's data folder, or the folder the launcher is in (else it is looked for)
//   --list             what is finished there
//   --find [ADDRESSES] the handhelds that are waiting on this PC's networks, or among these addresses
//   --to ADDRESS --code CODE [--mods textures,hd_models,sculpt]   sends, all finished ones without --mods
//   --cutscenes        with --list or --to: the finished English cutscenes in place of the Mods
//   --game FOLDER      the game's folder (else the launcher's setting, or where Steam has it)
//   --files z016_us,z020_us   only those of these files of the game
//   --silence SECONDS  gives a handheld up that was silent this long (60 without it)
//
// Exit code 0: done, and every Mod sent was added. 1: not. 2: the arguments can't be read.
using System;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Text;
using System.Windows.Forms;

namespace ModSender
{
    static class Program
    {
        [STAThread]
        static int Main(string[] args)
        {
            string data = null, to = null, code = null, words = null, among = null, game = null, files = null;
            int silence = 0;
            bool list = false, find = false, cutscenes = false;
            for (int i = 0; i < args.Length; i++)
            {
                if (args[i] == "--list") list = true;
                else if (args[i] == "--find")
                {
                    find = true;
                    if (i + 1 < args.Length && !args[i + 1].StartsWith("--")) among = args[++i];
                }
                else if (args[i] == "--cutscenes") cutscenes = true;
                else if (args[i] == "--game" && i + 1 < args.Length) game = args[++i];
                else if (args[i] == "--files" && i + 1 < args.Length) files = args[++i];
                else if (args[i] == "--data" && i + 1 < args.Length) data = args[++i];
                else if (args[i] == "--to" && i + 1 < args.Length) to = args[++i];
                else if (args[i] == "--code" && i + 1 < args.Length) code = args[++i];
                else if (args[i] == "--mods" && i + 1 < args.Length) words = args[++i];
                else if (args[i] == "--silence" && i + 1 < args.Length && Int32.TryParse(args[i + 1], out silence) && silence > 0) i++;
                else return Usage();
            }
            string folder = data != null ? Launcher.Resolve(data) : Launcher.Find();
            if (!list && !find && to == null)
            {
                if (code != null || words != null || cutscenes || game != null || files != null) return Usage();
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
            List<Mod> mods = cutscenes ? Cutscenes.Finished(game) : Launcher.Mods(folder);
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

        static int Usage()
        {
            Console.WriteLine("--data FOLDER [--cutscenes --game FOLDER]  --list | --find | --to ADDRESS --code CODE [--mods textures,hd_models,sculpt | --files z016_us]");
            return 2;
        }
    }
}
