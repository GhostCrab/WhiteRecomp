// SPDX-License-Identifier: GPL-3.0-or-later
// Where Upstream's launcher keeps its data, where the game is, and which Mods it has finished there. Everything here only reads: the
// one place this program writes to is its own folder (Workshop, Tools.cs).
using System;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Text.RegularExpressions;

namespace ModSender
{
    /// One file of a Mod: its name as the App is told it, and where it is (or, for a marker, what is sent of it).
    sealed class ModFile
    {
        public string Name, Path;
        public byte[] Content; // (null: the file at Path)
        public long Size;
        public byte[] Sum;
        public long Place, Frames; // (of a cutscene: where it begins in the game's file, and how many pictures it has)

        public Stream Open()
        {
            if (Content != null) return new MemoryStream(Content, false);
            return new FileStream(Path, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete, 1 << 16, FileOptions.SequentialScan);
        }
    }

    /// A finished Mod: the number and the word the App and the command line know it by (the App's PcMod.java).
    sealed class Mod
    {
        public int Id;
        public string Word, Label, Folder, About = "";
        public string Voices = ""; // (the language they were made for, or are of; empty where it doesn't matter)
        public List<ModFile> Files = new List<ModFile>();
        // (of one of the game's files with cutscenes, Cutscenes.cs: Files are the finished ones, Scenes all of them, each with the game's file
        // as its Path and as its Size how much of that it takes, 0 where the original isn't there any more)
        public string Index, IndexName;
        public List<ModFile> Scenes = new List<ModFile>();

        public long Bytes
        {
            get { long sum = 0; foreach (ModFile f in Files) sum += f.Size; return sum; }
        }

        public override string ToString()
        {
            return Label + ", " + Launcher.Size(Bytes) + (About.Length == 0 ? "" : " (" + About + ")");
        }
    }

    static class Launcher
    {
        const string DataName = "WhiteRecomp_data", PointerName = "WhiteRecomp_data_folder.txt", OldName = "ff13-launcher";
        const string HdMarker = "whiterecomp_hd.txt", GuiMarker = "whiterecomp_hd_gui.txt";

        /// Whether that lies on a drive of this PC, by its name alone: nothing is asked of a network for it. For every folder that the Player
        /// didn't pick: a text file beside this program can name one (Pointed), and programs in it are started (Tools.cs). What another
        /// computer holds, others may have written.
        public static bool OnThisPc(string path)
        {
            try
            {
                string full = System.IO.Path.GetFullPath(path); // (//server/share becomes \\server\share; \\?\ is refused by it or below)
                if (full.Length < 3 || full[1] != ':') return false;
                DriveType kind = new DriveInfo(full.Substring(0, 1)).DriveType; // (a letter can stand for a network's folder)
                return kind == DriveType.Fixed || kind == DriveType.Removable || kind == DriveType.Ram;
            }
            catch (ArgumentException) { return false; }
            catch (NotSupportedException) { return false; }
            catch (IOException) { return false; }
            catch (System.Security.SecurityException) { return false; }
        }

        /// The data folder by the launcher's own order (its datadir.odin), with this program's folder taken for the launcher's: null when
        /// none is found, or none on this PC. The last two places aren't the launcher's rule: that is where a downloaded launcher usually lies.
        public static string Find()
        {
            string recomp = Environment.GetEnvironmentVariable("RECOMPLAUNCHER_DATA");
            if (!String.IsNullOrEmpty(recomp) && OnThisPc(recomp) && Directory.Exists(recomp)) return recomp;
            string home = AppDomain.CurrentDomain.BaseDirectory;
            string local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
            foreach (string beside in new string[] { home, local })
            {
                string pointed = Pointed(beside);
                if (pointed != null) return pointed;
            }
            string old = System.IO.Path.Combine(local, OldName);
            if (OnThisPc(old) && File.Exists(System.IO.Path.Combine(old, "settings.txt"))) return old;
            string profile = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
            foreach (string at in new string[] {
                home, System.IO.Path.Combine(profile, "Downloads"), Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory) })
            {
                string data = System.IO.Path.Combine(at, DataName);
                if (OnThisPc(data) && Directory.Exists(data)) return data;
            }
            return null;
        }

        /// The data folder that a pointer file in that folder names, as far as it is there.
        static string Pointed(string folder)
        {
            try
            {
                string pointer = System.IO.Path.Combine(folder, PointerName);
                if (!OnThisPc(pointer) || !File.Exists(pointer)) return null;
                string named = File.ReadAllText(pointer).Trim();
                return named.Length > 0 && System.IO.Path.IsPathRooted(named) && OnThisPc(named) && Directory.Exists(named) ? named : null;
            }
            catch (IOException) { return null; }
            catch (UnauthorizedAccessException) { return null; }
            catch (ArgumentException) { return null; } // (no path)
        }

        /// What the Player picked: the data folder itself, or the folder the launcher is in.
        public static string Resolve(string picked)
        {
            if (File.Exists(System.IO.Path.Combine(picked, "settings.txt"))) return picked;
            string inside = System.IO.Path.Combine(picked, DataName);
            if (Directory.Exists(inside)) return inside;
            return Pointed(picked) ?? picked;
        }

        /// The one that the launcher's settings name, when it is on this PC; else empty.
        public static string GameFolder(string data)
        {
            string settings = System.IO.Path.Combine(data, "settings.txt");
            if (!File.Exists(settings)) return "";
            foreach (string line in File.ReadAllLines(settings))
            {
                if (!line.StartsWith("game_dir ", StringComparison.Ordinal)) continue;
                string named = line.Substring(9).Trim();
                return named.Length > 0 && OnThisPc(named) ? named : "";
            }
            return "";
        }

        /// The finished Mods, in the order the window shows them.
        public static List<Mod> Mods(string data)
        {
            List<Mod> mods = new List<Mod>();
            Mod textures = Textures(data);
            if (textures != null) mods.Add(textures);
            Mod models = Models(System.IO.Path.Combine(data, "hdmodels", "out"), 2, "hd_models", "HD Models+",
                new string[] { "lightning", "snow", "sazh", "hope", "vanille", "fang" });
            if (models != null) mods.Add(models);
            Mod sculpt = Models(System.IO.Path.Combine(data, "sculpt", "out"), 3, "sculpt", "Body Sculpting",
                new string[] { "c201", "c205", "c206" });
            if (sculpt != null) mods.Add(sculpt);
            return mods;
        }

        static Mod Textures(string data)
        {
            string game = GameFolder(data);
            string folder = null;
            if (game.Length > 0)
            {
                string beside = System.IO.Path.Combine(game, "white_data_hd");
                if (File.Exists(System.IO.Path.Combine(beside, HdMarker)) || File.Exists(System.IO.Path.Combine(beside, GuiMarker))) folder = beside;
            }
            if (folder == null) folder = System.IO.Path.Combine(data, "hd");
            // (the launcher writes its marker last: without it the textures aren't finished)
            if (!File.Exists(System.IO.Path.Combine(folder, HdMarker))) return null;
            Mod mod = new Mod { Id = 1, Word = "textures", Label = "HD Textures", Folder = folder };
            Add(mod, folder, HdMarker);
            foreach (string line in File.ReadAllLines(System.IO.Path.Combine(folder, HdMarker)))
            {
                if (line.Trim() == "region=u") mod.Voices = "English";
                if (line.Trim() == "region=c") mod.Voices = "Japanese";
            }
            Add(mod, folder, GuiMarker);
            AddMatching(mod, folder, "sys", new Regex("^(filelist|filelist_scr|white_img|white_scr)[uc]\\.win32\\.bin$", RegexOptions.IgnoreCase));
            AddMatching(mod, folder, "zone", new Regex("^white_z\\d{3}[a-z]?[uc]_img\\.win32\\.bin$", RegexOptions.IgnoreCase));
            string fonts = System.IO.Path.Combine(folder, "hd_textures");
            if (Directory.Exists(fonts))
            {
                foreach (string file in Directory.GetFiles(fonts, "*", SearchOption.AllDirectories))
                {
                    string name = "hd_textures/" + file.Substring(fonts.Length + 1).Replace('\\', '/');
                    if (name.EndsWith(".dds", StringComparison.OrdinalIgnoreCase)
                        || name.Equals("hd_textures/hash_database.txt", StringComparison.OrdinalIgnoreCase)) Add(mod, folder, name);
                }
                if (mod.Files.Exists(f => f.Name.StartsWith("hd_textures/"))) mod.About = "with HD Fonts and GUI";
            }
            return mod;
        }

        static Mod Models(string folder, int id, string word, string label, string[] markers)
        {
            Mod mod = new Mod { Id = id, Word = word, Label = label, Folder = folder };
            List<string> characters = new List<string>();
            foreach (string marker in markers)
            {
                if (!File.Exists(System.IO.Path.Combine(folder, marker + ".txt"))) continue;
                characters.Add(Character(marker));
                Add(mod, folder, marker + ".txt");
            }
            if (characters.Count == 0) return null;
            mod.About = String.Join(", ", characters.ToArray());
            foreach (string model in new string[] { "c001", "c003", "c004", "c005", "c006", "c201", "c202", "c203", "c204", "c205", "c206" })
            {
                Add(mod, folder, "chr/pc/" + model + "/bin/" + model + ".win32.trb");
                Add(mod, folder, "chr/pc/" + model + "/bin/" + model + ".win32.imgb");
            }
            return mod;
        }

        static string Character(string marker)
        {
            switch (marker)
            {
                case "c201": return "Lightning";
                case "c205": return "Vanille";
                case "c206": return "Fang";
                default: return Char.ToUpperInvariant(marker[0]) + marker.Substring(1);
            }
        }

        static void AddMatching(Mod mod, string folder, string sub, Regex names)
        {
            string at = System.IO.Path.Combine(folder, sub);
            if (!Directory.Exists(at)) return;
            string[] files = Directory.GetFiles(at);
            Array.Sort(files, StringComparer.OrdinalIgnoreCase);
            foreach (string file in files)
            {
                string name = System.IO.Path.GetFileName(file);
                if (names.IsMatch(name)) Add(mod, folder, sub + "/" + name);
            }
        }

        /// The file of that name in the folder, if it is there. The launcher's markers name files on this PC (which download the Mod was
        /// made from, and where it lies): those lines aren't sent.
        static void Add(Mod mod, string folder, string name)
        {
            FileInfo file = new FileInfo(System.IO.Path.Combine(folder, name.Replace('/', '\\')));
            if (!file.Exists) return;
            ModFile added = new ModFile { Name = name, Path = file.FullName, Size = file.Length };
            if (name == HdMarker || name == GuiMarker)
            {
                StringBuilder kept = new StringBuilder();
                foreach (string line in File.ReadAllLines(file.FullName))
                {
                    if (!Regex.IsMatch(line, "^\\s*(zip|zip_path|archive|archive_path)=")) kept.Append(line).Append('\n');
                }
                added.Content = new UTF8Encoding(false).GetBytes(kept.ToString());
                added.Size = added.Content.Length;
            }
            mod.Files.Add(added);
        }

        public static string Size(long bytes)
        {
            if (bytes >= 1000000000L) return (bytes / 1e9).ToString("0.0") + " GB";
            return (bytes / 1e6).ToString("0.0") + " MB";
        }
    }
}
