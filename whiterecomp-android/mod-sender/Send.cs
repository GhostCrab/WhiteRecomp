// SPDX-License-Identifier: GPL-3.0-or-later
// Sending to the App: finding it on the network by calling it (this program never listens, so Windows asks for no firewall exception),
// and the transfer itself. The handshake and the frames are told in the App's PcWire.java; the two have to change together.
using System;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Threading.Tasks;

namespace ModSender
{
    /// Why it didn't go, in words for the Player.
    class SendFailed : Exception
    {
        public SendFailed(string words) : base(words) { }
    }

    /// The connection is gone, or there never was one: another may do (Making.cs).
    sealed class BrokeOff : SendFailed
    {
        public BrokeOff(string words) : base(words) { }
    }

    sealed class WrongCode : SendFailed
    {
        public WrongCode(string words) : base(words) { }
    }

    static class Find
    {
        public const int Port = 47813, Ports = 5;

        /// The addresses of this PC's own networks: each of the 254 beside it, which a home network and a shared USB connection are within.
        public static List<IPAddress> Neighbours()
        {
            List<IPAddress> near = new List<IPAddress>();
            HashSet<string> seen = new HashSet<string>();
            foreach (NetworkInterface nic in NetworkInterface.GetAllNetworkInterfaces())
            {
                if (nic.OperationalStatus != OperationalStatus.Up || nic.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
                foreach (UnicastIPAddressInformation own in nic.GetIPProperties().UnicastAddresses)
                {
                    byte[] a = own.Address.GetAddressBytes();
                    bool home = a.Length == 4 && (a[0] == 10 || a[0] == 192 && a[1] == 168 || a[0] == 172 && a[1] >= 16 && a[1] < 32);
                    if (!home || !seen.Add(a[0] + "." + a[1] + "." + a[2])) continue;
                    for (int last = 1; last < 255; last++)
                    {
                        if (last != a[3]) near.Add(new IPAddress(new byte[] { a[0], a[1], a[2], (byte)last }));
                    }
                }
            }
            return near;
        }

        /// The handhelds among these that are waiting for a PC, as "address" or "address:port".
        public static List<string> Waiting(List<IPAddress> addresses)
        {
            for (int port = Port; port < Port + Ports; port++)
            {
                List<Task<string>> asked = new List<Task<string>>();
                foreach (IPAddress address in addresses) asked.Add(Ask(address, port));
                Task.WaitAll(asked.ToArray());
                List<string> found = new List<string>();
                foreach (Task<string> one in asked) if (one.Result != null) found.Add(one.Result);
                if (found.Count > 0) return found;
            }
            return new List<string>();
        }

        static async Task<string> Ask(IPAddress address, int port)
        {
            try
            {
                using (TcpClient client = new TcpClient(address.AddressFamily))
                {
                    Task connect = client.ConnectAsync(address, port);
                    if (await Task.WhenAny(connect, Task.Delay(1500)) != connect) return null;
                    await connect;
                    NetworkStream stream = client.GetStream();
                    byte[] hello = Transfer.Hello(Transfer.Random32(), Transfer.Mods);
                    await stream.WriteAsync(hello, 0, hello.Length);
                    byte[] answer = new byte[4];
                    Task<int> read = stream.ReadAsync(answer, 0, 4);
                    if (await Task.WhenAny(read, Task.Delay(3000)) != read || await read < 4) return null;
                    if (Encoding.ASCII.GetString(answer) != "WRPC") return null;
                    return port == Port ? address.ToString() : address + ":" + port;
                }
            }
            catch (SocketException) { return null; }
            catch (IOException) { return null; }
            catch (ObjectDisposedException) { return null; }
        }
    }

    /// One transfer, of Mods or of cutscenes. Say is told what goes on; At how far it is, in bytes. A thread of its own reads what the App
    /// says, so that its signs of life are heard while a piece waits to go out.
    sealed class Transfer
    {
        const int Offer = 1, Plan = 2, Refuse = 3, FileStart = 4, Data = 5, FileOk = 6, ModDone = 7, Result = 8, Working = 9, Bye = 10, Needs = 11, Here = 12;
        public const int Mods = 1, Cutscenes = 2;
        /// The frames that may wait here for being asked for: the App has never more than one or two on their way.
        const int MostWaiting = 8;
        const int PieceBytes = 1 << 18;

        public Action<string> Say = delegate { };
        public Action<long, long> At = delegate { };
        volatile bool cancelled;
        /// The seconds after which a transfer is given up in which nothing could be written and nothing came (the tests take less).
        public int SilenceSeconds = 60;
        /// How long it sends nothing before it says that it is there, which also tells it of a connection that is gone.
        public int BeatMs = 5000;
        volatile bool silent;
        long lastHeard; // (when last a piece went out or something came in, by the clock below)
        readonly System.Diagnostics.Stopwatch clock = System.Diagnostics.Stopwatch.StartNew();
        Timer watch;
        TcpClient client;
        Stream stream;
        HMACSHA256 sends, hears;
        long sent, heard;
        readonly Queue<KeyValuePair<int, byte[]>> came = new Queue<KeyValuePair<int, byte[]>>(); // (what the App said and nobody asked for yet; guards itself)
        bool readerOver;
        volatile string waits = "";
        Timer closes; // (after Cancel)
        long lastSent; // (by the clock)

        /// From any thread. The App is told, unless nothing can be written now: then the connection just ends.
        public void Cancel()
        {
            cancelled = true;
            closes = new Timer(delegate
            {
                TcpClient open = client;
                if (open != null) open.Close();
            }, null, 1500, 1500);
        }

        void EndIfCancelled()
        {
            if (!cancelled) return;
            Write(Bye, new byte[0], 0);
            throw new SendFailed(""); // (Guarded has the words)
        }

        /// What the handheld waits for, in words that go on "The handheld waits: "; empty when it doesn't.
        public string WaitsFor
        {
            get { return waits; }
        }

        public static byte[] Random32()
        {
            byte[] random = new byte[32];
            using (RandomNumberGenerator generator = RandomNumberGenerator.Create()) generator.GetBytes(random);
            return random;
        }

        public static byte[] Hello(byte[] nonce, int kind)
        {
            byte[] hello = new byte[38];
            Encoding.ASCII.GetBytes("WRPC").CopyTo(hello, 0);
            hello[4] = 1; // (version)
            hello[5] = (byte)kind;
            nonce.CopyTo(hello, 6);
            return hello;
        }

        /// A code as typed: case, spaces and dashes don't count, and O, I and L are read as 0, 1 and 1.
        public static string Normal(string typed)
        {
            return typed.ToUpperInvariant().Replace('O', '0').Replace('I', '1').Replace('L', '1').Replace("-", "").Replace(" ", "");
        }

        /// The address, with its port if one was typed; without, the first of the App's ports that answers.
        static TcpClient Connect(string address)
        {
            string host = address.Trim();
            int port = 0, colon = host.LastIndexOf(':');
            if (colon > 0 && host.IndexOf(':') == colon)
            {
                if (!Int32.TryParse(host.Substring(colon + 1), out port) || port < 1 || port > 65535) throw new SendFailed("That address can't be read.");
                host = host.Substring(0, colon);
            }
            if (host.Length == 0) throw new SendFailed("Type the address that the handheld shows.");
            for (int at = port != 0 ? port : Find.Port; ; at++)
            {
                TcpClient client = new TcpClient();
                try
                {
                    if (!client.ConnectAsync(host, at).Wait(5000)) throw new SocketException((int)SocketError.TimedOut);
                    return client;
                }
                catch (Exception e)
                {
                    if (!(e is SocketException || e is AggregateException)) throw;
                    client.Close();
                    if (port != 0 || at >= Find.Port + Find.Ports - 1)
                    {
                        throw new BrokeOff("No handheld answers at that address. Is \"Receive from a PC\" open there, and both on one network?");
                    }
                }
            }
        }

        /// Sends the ticked Mods. Gives what the App said of each; throws SendFailed when it didn't come to that.
        public List<string> Send(string address, string code, List<Mod> mods, out bool allAdded)
        {
            bool all = false;
            List<string> words = Guarded(delegate
            {
                long total = 0;
                foreach (Mod mod in mods) total += mod.Bytes;
                Sums(mods, total);
                Open(address, code, Mods);
                // (the handheld may wait for a charger before it reads on: longer than that the transfer is begun again)
                client.ReceiveTimeout = client.SendTimeout = 10 * 60 * 1000;
                Follow();
                return Run(mods, total, out all);
            });
            allAdded = all;
            return words;
        }

        void Open(string address, string code, int kind)
        {
            Say("Connecting...");
            client = Connect(address);
            client.NoDelay = true;
            stream = client.GetStream();
            Shake(Normal(code), kind);
        }

        List<string> Guarded(Func<List<string>> transfer)
        {
            try
            {
                return transfer();
            }
            catch (SendFailed)
            {
                if (cancelled) throw new SendFailed("Cancelled. Send again, and it goes on from there.");
                if (silent) throw new BrokeOff(Silent);
                throw;
            }
            catch (Exception e)
            {
                if (silent) throw new BrokeOff(Silent);
                if (cancelled) throw new SendFailed("Cancelled. Send again, and it goes on from there.");
                if (e is IOException || e is SocketException || e is ObjectDisposedException || e is InvalidOperationException)
                {
                    // (the handheld may have said why before it closed)
                    string why = LastWords();
                    if (why != null) throw new SendFailed(why);
                    throw new BrokeOff("The connection broke off. Send again, and it goes on from there.");
                }
                throw;
            }
            finally
            {
                if (watch != null) watch.Dispose();
                if (closes != null) closes.Dispose();
                if (client != null) client.Close();
            }
        }

        const string Silent = "The handheld stopped answering. Look whether it is still on the network, then send again: it goes on from there.";

        void Heard()
        {
            Interlocked.Exchange(ref lastHeard, clock.ElapsedMilliseconds);
        }

        /// From here on the App says every few seconds that it is there. A connection can be gone with no word of it reaching this PC, and
        /// a write then waits for many minutes: it is closed once nothing has moved and nothing has come for a while.
        void Watch()
        {
            Heard();
            TcpClient watched = client;
            watch = new Timer(delegate
            {
                if (clock.ElapsedMilliseconds - Interlocked.Read(ref lastHeard) < SilenceSeconds * 1000L) return;
                silent = true;
                watched.Close();
            }, null, 1000, 1000);
        }

        /// Reads what the App says until the connection ends. What it waits for is shown at once; all else waits for Expect.
        void Follow()
        {
            new Thread(delegate()
            {
                try
                {
                    while (true)
                    {
                        int type;
                        byte[] payload = Read(out type);
                        if (type == Working) Waits(Encoding.UTF8.GetString(payload));
                        else lock (came)
                        {
                            if (came.Count >= MostWaiting) throw new SendFailed(SomethingElse);
                            came.Enqueue(new KeyValuePair<int, byte[]>(type, payload));
                            Monitor.PulseAll(came);
                        }
                    }
                }
                catch (SendFailed e) // (a changed frame, or too many: nothing after it is believed)
                {
                    lock (came) came.Enqueue(new KeyValuePair<int, byte[]>(Refuse, Encoding.UTF8.GetBytes(e.Message)));
                    client.Close(); // (a piece may stand on its way out, and nobody reads it)
                }
                catch (Exception) { } // (closed, by whichever side: who waits for an answer is told so)
                lock (came)
                {
                    readerOver = true;
                    Monitor.PulseAll(came);
                }
            }) { IsBackground = true }.Start();
        }

        void Waits(string why)
        {
            if (why == waits) return;
            waits = why;
            Say(why.Length == 0 ? "Sending..." : "The handheld waits: " + why + ".");
        }

        /// Between two pieces: whether the Player ends the transfer, or the handheld does, which has said why.
        void Listen()
        {
            EndIfCancelled();
            lock (came)
            {
                foreach (KeyValuePair<int, byte[]> said in came) if (said.Key == Refuse) throw new SendFailed(Encoding.UTF8.GetString(said.Value));
                if (came.Count > 0) throw new SendFailed(SomethingElse);
            }
        }

        void Sums(List<Mod> mods, long total)
        {
            Say("Reading the files on this PC...");
            long done = 0;
            byte[] piece = new byte[PieceBytes];
            foreach (Mod mod in mods)
            {
                foreach (ModFile file in mod.Files)
                {
                    using (SHA256 sha = new SHA256Cng())
                    using (Stream input = file.Open())
                    {
                        long size = 0;
                        for (int n; (n = input.Read(piece, 0, piece.Length)) > 0; )
                        {
                            if (cancelled) throw new SendFailed("Cancelled.");
                            sha.TransformBlock(piece, 0, n, null, 0);
                            size += n;
                            At(done += n, total);
                        }
                        sha.TransformFinalBlock(piece, 0, 0);
                        if (size != file.Size) throw new SendFailed("A file of " + mod.Label + " changed while it was read. Wait for the launcher, then send again.");
                        file.Sum = sha.Hash;
                    }
                }
            }
        }

        static byte[] Hmac(byte[] key, string label, params byte[][] parts)
        {
            using (HMACSHA256 mac = new HMACSHA256(key))
            {
                List<byte> all = new List<byte>(Encoding.ASCII.GetBytes(label));
                foreach (byte[] part in parts) all.AddRange(part);
                return mac.ComputeHash(all.ToArray());
            }
        }

        void Shake(string code, int kind)
        {
            client.ReceiveTimeout = client.SendTimeout = 30 * 1000;
            byte[] mine = Random32(), hello = Hello(mine, kind);
            stream.Write(hello, 0, hello.Length);
            byte[] answer = new byte[38];
            Fill(answer, 0, 6);
            if (Encoding.ASCII.GetString(answer, 0, 4) != "WRPC") throw new SendFailed("That address isn't a handheld that waits for this program.");
            // (who has proved nothing yet puts no words of its own before the Player: the byte says which of these it is)
            if (answer[5] != 0)
            {
                throw new SendFailed(answer[5] == 1
                    ? "This program and WhiteRecomp on the handheld don't fit each other. Update both."
                    : "WhiteRecomp on the handheld can't receive " + (kind == Mods ? "mods" : "cutscenes") + " this way. Update it.");
            }
            Fill(answer, 6, 32);
            byte[] salt = new byte[64], theirs = new byte[32];
            Array.Copy(answer, 6, theirs, 0, 32);
            mine.CopyTo(salt, 0);
            theirs.CopyTo(salt, 32);
            byte[] key;
            using (Rfc2898DeriveBytes stretched = new Rfc2898DeriveBytes(Encoding.ASCII.GetBytes(code), salt, 200000, HashAlgorithmName.SHA256))
            {
                key = stretched.GetBytes(32);
            }
            byte[] proof = Hmac(key, "wr client", hello, answer);
            stream.Write(proof, 0, proof.Length);
            byte[] ok = new byte[1];
            Fill(ok, 0, 1);
            if (ok[0] != 0)
            {
                throw new WrongCode(ok[0] == 2
                    ? "Too many wrong codes. The handheld stopped listening: press New code there."
                    : "That code isn't the one on the handheld.");
            }
            byte[] theirProof = new byte[32];
            Fill(theirProof, 0, 32);
            // (nothing is sent to one that can't prove it knows the code too)
            if (!Same(theirProof, Hmac(key, "wr server", hello, answer))) throw new SendFailed("What answered doesn't know the code. Nothing was sent.");
            sends = new HMACSHA256(Hmac(key, "wr keys c", hello, answer));
            hears = new HMACSHA256(Hmac(key, "wr keys s", hello, answer));
        }

        static bool Same(byte[] a, byte[] b)
        {
            int differ = a.Length ^ b.Length;
            for (int i = 0; i < a.Length && i < b.Length; i++) differ |= a[i] ^ b[i];
            return differ == 0;
        }

        void Fill(byte[] into, int at, int count)
        {
            while (count > 0)
            {
                int n = stream.Read(into, at, count);
                if (n <= 0) throw new IOException("closed");
                Heard();
                at += n;
                count -= n;
            }
        }

        static void Big(List<byte> to, long value, int bytes)
        {
            for (int i = bytes - 1; i >= 0; i--) to.Add((byte)(value >> (8 * i)));
        }

        static long Big(byte[] from, int at, int bytes)
        {
            long value = 0;
            for (int i = 0; i < bytes; i++) value = value << 8 | from[at + i];
            return value;
        }

        static byte[] Sum(HMACSHA256 mac, long number, int type, byte[] payload, int length)
        {
            List<byte> head = new List<byte>(13);
            Big(head, number, 8);
            head.Add((byte)type);
            Big(head, length, 4);
            mac.Initialize();
            mac.TransformBlock(head.ToArray(), 0, 13, null, 0);
            mac.TransformFinalBlock(payload, 0, length);
            return mac.Hash;
        }

        void Write(int type, byte[] payload, int length)
        {
            byte[] sum = Sum(sends, sent++, type, payload, length);
            List<byte> head = new List<byte>(5);
            Big(head, length, 4);
            head.Add((byte)type);
            stream.Write(head.ToArray(), 0, 5);
            stream.Write(payload, 0, length);
            stream.Write(sum, 0, sum.Length);
            lastSent = clock.ElapsedMilliseconds;
            Heard();
        }

        byte[] Read(out int type)
        {
            byte[] head = new byte[5];
            Fill(head, 0, 5);
            long length = Big(head, 0, 4);
            type = head[4];
            if (length < 0 || length > 4 << 20) throw new IOException("a frame too large");
            byte[] payload = new byte[length], says = new byte[32];
            Fill(payload, 0, (int)length);
            Fill(says, 0, 32);
            if (!Same(says, Sum(hears, heard++, type, payload, (int)length))) throw new SendFailed("Something on the network changed what the handheld said. Send again.");
            return payload;
        }

        byte[] Expect(int wanted)
        {
            lock (came)
            {
                while (came.Count == 0)
                {
                    if (readerOver) throw new IOException("closed");
                    EndIfCancelled();
                    Monitor.Wait(came, 200);
                }
                KeyValuePair<int, byte[]> said = came.Dequeue();
                if (said.Key == Refuse) throw new SendFailed(Encoding.UTF8.GetString(said.Value));
                if (said.Key != wanted) throw new SendFailed(SomethingElse);
                return said.Value;
            }
        }

        const string SomethingElse = "The handheld answered with something else. Update this program and WhiteRecomp.";

        /// What the handheld said last, when writing to it failed; null when nothing can be read.
        string LastWords()
        {
            if (hears == null) return null;
            long until = clock.ElapsedMilliseconds + 3000;
            lock (came)
            {
                while (true)
                {
                    foreach (KeyValuePair<int, byte[]> said in came) if (said.Key == Refuse) return Encoding.UTF8.GetString(said.Value);
                    int left = (int)(until - clock.ElapsedMilliseconds);
                    if (readerOver || left <= 0 || !Monitor.Wait(came, left)) return null;
                }
            }
        }

        List<string> Run(List<Mod> mods, long total, out bool allAdded)
        {
            List<byte> offer = new List<byte>();
            offer.Add((byte)mods.Count);
            foreach (Mod mod in mods)
            {
                offer.Add((byte)mod.Id);
                Big(offer, mod.Files.Count, 4);
                foreach (ModFile file in mod.Files)
                {
                    byte[] name = Encoding.UTF8.GetBytes(file.Name);
                    Big(offer, name.Length, 2);
                    offer.AddRange(name);
                    Big(offer, file.Size, 8);
                    offer.AddRange(file.Sum);
                }
            }
            if (offer.Count > 4 << 20) throw new SendFailed("That is more files than can be sent at once. Send the mods one by one.");
            Write(Offer, offer.ToArray(), offer.Count);
            byte[] plan = Expect(Plan);
            Watch();
            long done = 0;
            for (int i = 0; i + 8 <= plan.Length; i += 8) done += Big(plan, i, 8);
            if (done > 0) Say(Launcher.Size(done) + " is on the handheld already. Sending the rest...");
            else Say("Sending...");
            At(done, total);

            List<string> words = new List<string>();
            allAdded = true;
            byte[] piece = new byte[PieceBytes];
            int at = 0;
            foreach (Mod mod in mods)
            {
                for (int index = 0; index < mod.Files.Count; index++, at += 8)
                {
                    ModFile file = mod.Files[index];
                    long have = Big(plan, at, 8);
                    // (once more when what arrived doesn't match: the file starts anew)
                    for (int tries = 0; have < file.Size; tries++)
                    {
                        List<byte> start = new List<byte>(13);
                        start.Add((byte)mod.Id);
                        Big(start, index, 4);
                        Big(start, have, 8);
                        Write(FileStart, start.ToArray(), 13);
                        using (Stream input = file.Open())
                        {
                            input.Seek(have, SeekOrigin.Begin);
                            for (long left = file.Size - have; left > 0; )
                            {
                                int n = input.Read(piece, 0, (int)Math.Min(piece.Length, left));
                                if (n <= 0) throw new SendFailed("A file of " + mod.Label + " changed while it was sent. Send again.");
                                Write(Data, piece, n);
                                Listen();
                                left -= n;
                                At(done += n, total);
                            }
                        }
                        if (Expect(FileOk)[0] == 1) break;
                        done -= file.Size;
                        have = 0;
                        if (tries > 0) throw new SendFailed("A file of " + mod.Label + " arrives changed again and again. Did it change on the PC? Send again.");
                    }
                }
                Say("The handheld is adding " + mod.Label + "...");
                Write(ModDone, new byte[] { (byte)mod.Id }, 1);
                byte[] result = Expect(Result);
                if (result[0] != 1) allAdded = false;
                words.Add(Encoding.UTF8.GetString(result, 1, result.Length - 1));
                Say(words[words.Count - 1]);
            }
            Write(Bye, new byte[0], 0);
            return words;
        }

        // ---- cutscenes

        /// Sends of these what the handheld needs, each summed just before it goes. Gives what is to be told; throws SendFailed when it didn't
        /// come to an end. (What the PC still has to make can come in further offers: PcWire.java)
        public List<string> SendCutscenes(string address, string code, List<Mod> files, out bool allTaken)
        {
            bool all = false;
            List<string> words = Guarded(delegate
            {
                Open(address, code, Cutscenes);
                // (while a game runs there the transfer stands, for hours: Watch sees to a connection that is gone)
                client.ReceiveTimeout = client.SendTimeout = 0;
                Follow();
                Watch();
                return Send(files, out all);
            });
            allTaken = all;
            return words;
        }

        /// Sends what is ready, and what is made meanwhile, until all of it is. Throws BrokeOff when another connection may go on with it.
        public void SendCutscenes(string address, string code, Making making)
        {
            Guarded(delegate
            {
                Open(address, code, Cutscenes);
                client.ReceiveTimeout = client.SendTimeout = 0;
                Follow();
                Watch();
                string quality;
                List<string> voices;
                HashSet<string> needed = Needed(out quality, out voices);
                making.Needs(needed, quality, voices);
                while (!making.Finished)
                {
                    Listen();
                    if (clock.ElapsedMilliseconds - lastSent > BeatMs) Write(Working, new byte[0], 0);
                    Piece piece = making.Next();
                    if (piece == null) continue;
                    Mod one = new Mod { Id = piece.File.Id, Label = piece.File.Label, Index = piece.File.Index, IndexName = piece.File.IndexName };
                    one.Files.Add(piece.Mp4);
                    List<string> not = new List<string>();
                    Offered(new List<Mod> { one }, piece.Word, new List<string>(), not);
                    making.Answered(piece, not.Count == 0 ? null : not[0]);
                }
                Write(Bye, new byte[0], 0);
                return null;
            });
        }

        /// The App's first words: what it needs, each "NAME PLACE PICTURES", in which quality, and for which voices.
        HashSet<string> Needed(out string quality, out List<string> voices)
        {
            voices = new List<string>();
            HashSet<string> needed = new HashSet<string>();
            quality = "";
            foreach (string line in Encoding.UTF8.GetString(Expect(Needs)).Split('\n'))
            {
                if (line.StartsWith("need ", StringComparison.Ordinal)) needed.Add(line.Substring(5));
                if (line.StartsWith("voices ", StringComparison.Ordinal)) voices.Add(line.Substring(7));
                if (line.StartsWith("quality ", StringComparison.Ordinal)) quality = line.Substring(8);
            }
            return needed;
        }

        List<string> Send(List<Mod> files, out bool all)
        {
            string quality;
            List<string> voices;
            HashSet<string> needed = Needed(out quality, out voices);
            int others = files.Count;
            files = ModSender.Cutscenes.For(files, voices);
            others -= files.Count;
            if (files.Count == 0) throw new SendFailed(Making.NoneFor(voices));
            List<Mod> offered = new List<Mod>();
            int there = 0, foreign = 0;
            foreach (Mod file in files)
            {
                Mod part = new Mod { Id = file.Id, Label = file.Label, Index = file.Index, IndexName = file.IndexName };
                foreach (ModFile cutscene in file.Files)
                {
                    if (needed.Contains(cutscene.Name + " " + cutscene.Place + " " + cutscene.Frames)) part.Files.Add(cutscene);
                    else if (Known(needed, cutscene.Name)) foreign++;
                    else there++;
                }
                if (part.Files.Count > 0) offered.Add(part);
            }
            List<string> words = new List<string>();
            all = foreign == 0;
            if (foreign > 0) words.Add("Not sent: " + foreign + " that are of another edition of the game than the one on the handheld.");
            if (others > 0) words.Add("Those of the other voices weren\u2019t sent: the handheld wants the ones with " + files[0].Voices + " voices.");
            if (there > 0) words.Add(there == 1 ? "1 cutscene was on the handheld already." : there + " cutscenes were on the handheld already.");
            List<string> not = new List<string>();
            if (offered.Count > 0) Offered(offered, "found", words, not);
            foreach (string why in not) words.Add("Not taken: " + why + ".");
            all &= not.Count == 0;
            if (offered.Count == 0 && foreign == 0) words.Add("The handheld needs nothing of this.");
            Write(Bye, new byte[0], 0);
            return words;
        }

        static bool Known(HashSet<string> needed, string name)
        {
            foreach (string one in needed) if (one.StartsWith(name + " ", StringComparison.Ordinal)) return true;
            return false;
        }

        static void Named(List<byte> to, string text)
        {
            byte[] bytes = Encoding.UTF8.GetBytes(text);
            Big(to, bytes.Length, 2);
            to.AddRange(bytes);
        }

        /// Offers these and sends each. quality: the App's word for theirs. not: gets why one wasn't taken, in the App's words
        void Offered(List<Mod> files, string quality, List<string> words, List<string> not)
        {
            List<byte> offer = new List<byte>();
            offer.Add((byte)quality.Length);
            offer.AddRange(Encoding.ASCII.GetBytes(quality));
            offer.Add((byte)files.Count);
            long total = 0, done = 0;
            foreach (Mod file in files)
            {
                Named(offer, file.IndexName);
                Named(offer, file.Index);
                offer.Add((byte)file.Files.Count);
                foreach (ModFile cutscene in file.Files)
                {
                    Named(offer, cutscene.Name);
                    Big(offer, cutscene.Size, 8);
                    total += cutscene.Size;
                }
            }
            Write(Offer, offer.ToArray(), offer.Count);
            int index = 0, taken = 0, count = 0;
            foreach (Mod file in files) count += file.Files.Count;
            byte[] piece = new byte[PieceBytes];
            foreach (Mod file in files)
            {
                foreach (ModFile cutscene in file.Files)
                {
                    // (one that is being read is shown as sent: that takes a moment)
                    for (int tries = 0; ; tries++)
                    {
                        Say("Sending cutscene " + (index + 1) + " of " + count + ", from " + file.Label + "...");
                        byte[] sum = Sum(cutscene, file.Label, piece);
                        List<byte> start = new List<byte>(36);
                        Big(start, index, 4);
                        start.AddRange(sum);
                        Write(FileStart, start.ToArray(), 36);
                        long have = Big(Expect(Here), 0, 8);
                        if (have < 0 || have > cutscene.Size) throw new SendFailed(SomethingElse);
                        At(done + have, total);
                        using (Stream input = OpenHere(cutscene, file.Label))
                        {
                            input.Seek(have, SeekOrigin.Begin);
                            for (long at = have; at < cutscene.Size; )
                            {
                                int n = ReadHere(input, piece, (int)Math.Min(piece.Length, cutscene.Size - at), file.Label);
                                if (n <= 0) throw new SendFailed(file.Label + " changed while it was sent. Send again.");
                                Write(Data, piece, n);
                                Listen();
                                At(done + (at += n), total);
                            }
                        }
                        byte[] answer = Expect(FileOk);
                        if (answer[0] == 1) { taken++; break; }
                        if (answer[0] == 2) { not.Add(Encoding.UTF8.GetString(answer, 1, answer.Length - 1)); break; }
                        if (tries > 0) throw new SendFailed(file.Label + " arrives changed again and again. Did it change on the PC? Send again.");
                    }
                    done += cutscene.Size;
                    index++;
                }
            }
            if (taken > 0) words.Add(taken == 1 ? "1 cutscene is on the handheld now." : taken + " cutscenes are on the handheld now.");
        }

        // (a file on this PC that can't be read mustn't pass for a connection that broke off)
        static Stream OpenHere(ModFile file, string label)
        {
            try { return file.Open(); }
            catch (IOException e) { throw new SendFailed(label + " can\u2019t be read on this PC: " + e.Message); }
            catch (UnauthorizedAccessException e) { throw new SendFailed(label + " can\u2019t be read on this PC: " + e.Message); }
        }

        static int ReadHere(Stream input, byte[] into, int count, string label)
        {
            try { return input.Read(into, 0, count); }
            catch (IOException e) { throw new SendFailed(label + " can\u2019t be read on this PC: " + e.Message); }
        }

        /// (read whole before it goes, with a sign of life every few seconds)
        byte[] Sum(ModFile file, string label, byte[] piece)
        {
            using (SHA256 sha = new SHA256Cng())
            using (Stream input = OpenHere(file, label))
            {
                long size = 0;
                for (int n; (n = ReadHere(input, piece, piece.Length, label)) > 0; )
                {
                    Listen();
                    if (clock.ElapsedMilliseconds - lastSent > BeatMs) Write(Working, new byte[0], 0);
                    sha.TransformBlock(piece, 0, n, null, 0);
                    size += n;
                }
                sha.TransformFinalBlock(piece, 0, 0);
                if (size != file.Size) throw new SendFailed(label + " changed while it was read. Send again.");
                return sha.Hash;
            }
        }
    }
}
