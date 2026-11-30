// Lanzador de RyuClick para Windows: un solo .exe que lleva dentro la aplicación y su Java.
// La primera vez descomprime todo en %LOCALAPPDATA%\RyuClick\<versión> y después solo lo abre.
// Lo compila packaging/windows/build-exe.ps1 con el csc de .NET Framework que trae Windows.
using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Windows.Forms;

[assembly: AssemblyTitle("RyuClick")]
[assembly: AssemblyProduct("RyuClick")]
[assembly: AssemblyDescription("Receptor de RyuClick: controla el PC desde el telefono")]

static class Launcher
{
    const string MainClass = "com.ryuclick.desktop.RyuClickDesktop";

    [STAThread]
    static int Main(string[] args)
    {
        try
        {
            string root = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "RyuClick");
            string appDir = Path.Combine(root, AppInfo.Version);
            if (!File.Exists(Path.Combine(appDir, ".complete")))
            {
                Extract(root, appDir);
            }
            Start(appDir, args);
            RemoveOldVersions(root, appDir);
            return 0;
        }
        catch (Exception e)
        {
            MessageBox.Show("No se pudo abrir RyuClick:\n\n" + e.Message, "RyuClick",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
            return 1;
        }
    }

    static void Extract(string root, string appDir)
    {
        Directory.CreateDirectory(root);
        // Se descomprime aparte y se renombra al final: un corte a mitad no deja una copia rota.
        string temp = appDir + ".tmp-" + Process.GetCurrentProcess().Id;
        if (Directory.Exists(temp)) Directory.Delete(temp, true);
        using (Stream zip = Assembly.GetExecutingAssembly().GetManifestResourceStream("app.zip"))
        using (ZipArchive archive = new ZipArchive(zip, ZipArchiveMode.Read))
        {
            archive.ExtractToDirectory(temp);
        }
        File.WriteAllText(Path.Combine(temp, ".complete"), AppInfo.Version);
        if (Directory.Exists(appDir)) Directory.Delete(appDir, true);
        Directory.Move(temp, appDir);
    }

    static void Start(string appDir, string[] args)
    {
        string javaw = Path.Combine(appDir, "runtime", "bin", "javaw.exe");
        string extra = "";
        foreach (string a in args) extra += " \"" + a.Replace("\"", "\\\"") + "\"";
        ProcessStartInfo info = new ProcessStartInfo(javaw,
            "--enable-native-access=ALL-UNNAMED -cp \"" + Path.Combine(appDir, "lib", "*") + "\" "
                + MainClass + extra);
        info.WorkingDirectory = appDir;
        info.UseShellExecute = false;
        Process.Start(info);
    }

    // Borra las versiones anteriores ya descomprimidas. Si alguna está en uso, se deja para otro día.
    static void RemoveOldVersions(string root, string current)
    {
        foreach (string dir in Directory.GetDirectories(root))
        {
            if (string.Equals(dir, current, StringComparison.OrdinalIgnoreCase)) continue;
            try { Directory.Delete(dir, true); } catch (Exception) { }
        }
    }
}
