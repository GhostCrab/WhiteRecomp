// SPDX-License-Identifier: GPL-3.0-or-later
// The game on this PC, the cutscenes in its files, and which of them Convert Movies in WhiteRecomp for Windows has made smaller: an MP4 for each,
// beside the game's own file (launcher_src/movies.odin). Everything here only reads. The others are made by Making.cs.
using System;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Text.RegularExpressions;
using Microsoft.Win32;

namespace ModSender
{
    static class Cutscenes
    {
        const string Folder = "FINAL FANTASY XIII";
        /// The languages of the voices, by the names that the App uses for them, and what the names of their files have after the number.
        static readonly string[][] Languages = { new string[] { "English", "_us" }, new string[] { "Japanese", "" } };

        /// The game's folder: the launcher's own setting, else where Steam has it, by the launcher's rules (its game.odin). Null when there is none.
        public static string Game(string data)
        {
            string set = data == null ? "" : Launcher.GameFolder(data);
            if (IsGame(set)) return set;
            List<string> libraries = Libraries();
            foreach (string library in libraries)
            {
                string usual = Path.Combine(library, "steamapps", "common", Folder);
                if (IsGame(usual)) return usual;
            }
            // (a regional edition under another folder's name)
            foreach (string library in libraries)
            {
                try
                {
                    foreach (string folder in Directory.GetDirectories(Path.Combine(library, "steamapps", "common"))) if (IsGame(folder)) return folder;
                }
                catch (IOException) { }
                catch (UnauthorizedAccessException) { }
            }
            return null;
        }

        public static bool IsGame(string folder)
        {
            return folder.Length > 0 && folder.IndexOfAny(Path.GetInvalidPathChars()) < 0
                && File.Exists(Path.Combine(folder, "white_data", "prog", "win", "bin", "ffxiiiimg.exe"));
        }

        static List<string> Libraries()
        {
            List<string> roots = new List<string>(), all = new List<string>();
            using (RegistryKey steam = Registry.CurrentUser.OpenSubKey("Software\\Valve\\Steam"))
            {
                string path = steam == null ? null : steam.GetValue("SteamPath") as string;
                if (!String.IsNullOrEmpty(path)) roots.Add(path.Replace('/', '\\'));
            }
            foreach (string variable in new string[] { "ProgramFiles(x86)", "ProgramFiles" })
            {
                string programs = Environment.GetEnvironmentVariable(variable);
                if (!String.IsNullOrEmpty(programs)) roots.Add(Path.Combine(programs, "Steam"));
            }
            foreach (string root in roots)
            {
                if (!Launcher.OnThisPc(root)) continue;
                all.Add(root);
                try
                {
                    string list = Path.Combine(root, "steamapps", "libraryfolders.vdf");
                    if (!File.Exists(list)) continue;
                    foreach (Match path in Regex.Matches(File.ReadAllText(list), "^\\s*\"path\"\\s+\"([^\"]+)\"", RegexOptions.Multiline))
                    {
                        string library = path.Groups[1].Value.Replace("\\\\", "\\");
                        if (Launcher.OnThisPc(library)) all.Add(library);
                    }
                }
                catch (IOException) { }
                catch (UnauthorizedAccessException) { }
            }
            return all;
        }

        /// The game's files of which there is at least one finished cutscene, in the story's order.
        public static List<Mod> Finished(string game)
        {
            return All(game).FindAll(file => file.Files.Count > 0);
        }

        /// The game's files with cutscenes, in the story's order for one language after the other, each with all of its cutscenes (Scenes) and those that are finished
        /// (Files). What a conversion that was cut short left has other names (NAME.mp4.video.tmp.mp4) and isn't looked at; an MP4 that isn't
        /// whole counts as missing.
        public static List<Mod> All(string game)
        {
            List<Mod> files = new List<Mod>();
            foreach (string[] language in Languages) files.AddRange(All(game, language[0], language[1]));
            return files;
        }

        /// Those that the App has said it wants the cutscenes of; an App that doesn't say it wants the English ones.
        public static List<Mod> For(List<Mod> files, ICollection<string> voices)
        {
            return files.FindAll(file => voices.Count == 0 ? file.Voices == Languages[0][0] : voices.Contains(file.Voices));
        }

        static List<Mod> All(string game, string language, string voices)
        {
            List<Mod> files = new List<Mod>();
            string folder = Path.Combine(game, "white_data", "movie");
            if (!Directory.Exists(folder)) return files;
            string[] originals = Directory.GetFiles(folder, "z*" + voices + ".win32.wmp");
            Array.Sort(originals, StringComparer.OrdinalIgnoreCase);
            foreach (string original in originals)
            {
                string name = Path.GetFileName(original).ToLowerInvariant();
                if (!Regex.IsMatch(name, "^z\\d{3}" + voices + "\\.win32\\.wmp$")) continue; // (the game's own placeholders: z000_1_us)
                List<long[]> scenes = Scenes(original);
                if (scenes.Count == 0) continue;
                string word = name.Substring(0, name.IndexOf('.'));
                Mod file = new Mod { Id = Int32.Parse(name.Substring(1, 3)), Word = word, Label = word, Voices = language, Folder = folder, IndexName = name + ".heads" };
                StringBuilder index = new StringBuilder();
                long length = new FileInfo(original).Length;
                int broken = 0;
                for (int i = 0; i < scenes.Count; i++)
                {
                    long[] scene = scenes[i];
                    index.Append(String.Join(" ", Array.ConvertAll(scene, n => n.ToString()))).Append('\n');
                    string mp4 = name.Substring(0, name.Length - 4) + (scene[0] == 16 ? "" : "_" + scene[0]) + ".mp4";
                    long end = i + 1 < scenes.Count ? scenes[i + 1][0] : length;
                    file.Scenes.Add(new ModFile { Name = mp4, Path = original, Size = end > length || end <= scene[0] || length <= Discarded ? 0 : end - scene[0], Place = scene[0], Frames = scene[1] });
                    FileInfo there = new FileInfo(Path.Combine(folder, mp4));
                    if (!there.Exists) continue;
                    if (!Mp4.Whole(there.FullName, scene[1])) broken++;
                    else file.Files.Add(new ModFile { Name = mp4, Path = there.FullName, Size = there.Length, Place = scene[0], Frames = scene[1] });
                }
                file.Index = index.ToString();
                file.About = (file.Files.Count == scenes.Count ? scenes.Count == 1 ? "1 cutscene" : "all " + scenes.Count + " cutscenes" : file.Files.Count + " of " + scenes.Count + " cutscenes")
                    + (broken == 0 ? "" : ", " + broken + " not whole");
                files.Add(file);
            }
            return files;
        }

        /// The length that Discard Old Movies leaves of an original.
        const long Discarded = 4096;

        /// The cutscenes in a file, each "place frames width height rate rate_div": from their headers, or, where the launcher discarded the
        /// original, from the index that it kept beside it.
        static List<long[]> Scenes(string original)
        {
            List<long[]> found = new List<long[]>();
            using (FileStream file = new FileStream(original, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete))
            {
                byte[] head = new byte[48];
                if (Fill(file, 0, head, 16) && Encoding.ASCII.GetString(head, 0, 3) == "WMP")
                {
                    for (long at = 16; found.Count < 255 && Fill(file, at, head, 48) && Encoding.ASCII.GetString(head, 0, 3) == "KB2"; )
                    {
                        found.Add(new long[] { at, Little(head, 8), Little(head, 20), Little(head, 24), Little(head, 28), Little(head, 32) });
                        long length = Little(head, 4);
                        if (length == 0) break;
                        at += length + 8;
                    }
                }
            }
            string kept = original + ".heads";
            if (!File.Exists(kept)) return found;
            List<long[]> index = new List<long[]>();
            foreach (string line in File.ReadAllLines(kept))
            {
                string[] words = line.Split(new char[] { ' ' }, StringSplitOptions.RemoveEmptyEntries);
                long[] scene = new long[6];
                bool right = words.Length == 6;
                for (int i = 0; right && i < 6; i++) right = Int64.TryParse(words[i], out scene[i]);
                if (right && index.Count < 255) index.Add(scene);
            }
            return index.Count > found.Count ? index : found;
        }

        static long Little(byte[] from, int at)
        {
            return BitConverter.ToUInt32(from, at);
        }

        static bool Fill(Stream file, long at, byte[] into, int count)
        {
            file.Position = at;
            for (int have = 0; have < count; )
            {
                int n = file.Read(into, have, count - have);
                if (n <= 0) return false;
                have += n;
            }
            return true;
        }
    }

    /// Whether an MP4 is whole and has as many pictures as it should, by its own index. The App looks closer (Mp4.java); this keeps what can't be
    /// right off the list.
    static class Mp4
    {
        public static bool Whole(string path, long frames)
        {
            try
            {
                using (FileStream file = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete))
                {
                    byte[] moov = null;
                    bool media = false;
                    byte[] head = new byte[16];
                    for (long at = 0; at < file.Length; )
                    {
                        file.Position = at;
                        int have = 0;
                        for (int n; have < 16 && (n = file.Read(head, have, 16 - have)) > 0; ) have += n;
                        if (have < 8) return false;
                        long length = Big(head, 0), header = 8;
                        string type = Encoding.ASCII.GetString(head, 4, 4);
                        if (length == 1)
                        {
                            if (have < 16) return false;
                            length = Big(head, 8) << 32 | Big(head, 12);
                            header = 16;
                        }
                        else if (length == 0) length = file.Length - at;
                        if (length < header || length > file.Length - at) return false; // (it ends early)
                        if (type == "mdat") media = true;
                        if (type == "moov")
                        {
                            if (length > 16 << 20) return false;
                            moov = new byte[length - header];
                            file.Position = at + header;
                            int got = 0;
                            for (int n; got < moov.Length && (n = file.Read(moov, got, moov.Length - got)) > 0; ) got += n;
                            if (got < moov.Length) return false;
                        }
                        at += length;
                    }
                    return media && moov != null && Pictures(moov) == frames;
                }
            }
            catch (IOException) { return false; }
            catch (UnauthorizedAccessException) { return false; }
            catch (IndexOutOfRangeException) { return false; } // (a box that says more than it holds)
            catch (ArgumentException) { return false; }
        }

        /// How many the first track of pictures has; -1 without one.
        static long Pictures(byte[] moov)
        {
            foreach (int[] track in Boxes(moov, 0, moov.Length, "trak"))
            foreach (int[] media in Boxes(moov, track[0], track[1], "mdia"))
            {
                List<int[]> kind = Boxes(moov, media[0], media[1], "hdlr");
                if (kind.Count == 0 || Encoding.ASCII.GetString(moov, kind[0][0] + 8, 4) != "vide") continue;
                foreach (int[] inside in Boxes(moov, media[0], media[1], "minf"))
                foreach (int[] table in Boxes(moov, inside[0], inside[1], "stbl"))
                foreach (int[] sizes in Boxes(moov, table[0], table[1], "stsz")) return Big(moov, sizes[0] + 8);
            }
            return -1;
        }

        /// Where the boxes of that type begin and end that lie right in this part.
        static List<int[]> Boxes(byte[] all, int from, int to, string type)
        {
            List<int[]> found = new List<int[]>();
            while (to - from >= 8)
            {
                long length = Big(all, from);
                if (length < 8 || length > to - from) break;
                if (Encoding.ASCII.GetString(all, from + 4, 4) == type) found.Add(new int[] { from + 8, from + (int)length });
                from += (int)length;
            }
            return found;
        }

        static long Big(byte[] from, int at)
        {
            return (long)from[at] << 24 | (long)from[at + 1] << 16 | (long)from[at + 2] << 8 | from[at + 3];
        }
    }
}
