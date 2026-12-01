// Lanzador de RyuClick para Windows: un solo .exe que lleva dentro la aplicación y su Java.
//
// - Instala siempre en la misma carpeta, %LOCALAPPDATA%\RyuClick\app: el firewall de Windows guarda
//   los permisos por ruta de programa, así que con una ruta fija el permiso sobrevive a las
//   actualizaciones.
// - La primera vez crea una regla de entrada del firewall (solo UDP, redes privadas y de dominio) con
//   una única confirmación de Windows (UAC). Si el usuario la rechaza no se vuelve a preguntar al
//   abrir: la ventana de RyuClick muestra un botón "Permitir" para hacerlo cuando quiera.
// - Si ya hay una versión abierta, la trae al frente o pide cerrarla para actualizar.
//
// Lo compila packaging/windows/build-exe.ps1 con el csc de .NET Framework que trae Windows.
using System;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Windows.Forms;

[assembly: AssemblyTitle("RyuClick")]
[assembly: AssemblyProduct("RyuClick")]
[assembly: AssemblyDescription("Receptor de RyuClick: controla el PC desde el telefono")]

static class Launcher
{
    const string MainClass = "com.ryuclick.desktop.RyuClickDesktop";
    const string RuleName = "RyuClick";

    [DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr hWnd);
    [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);

    [STAThread]
    static int Main(string[] args)
    {
        try
        {
            string root = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "RyuClick");
            string appDir = Path.Combine(root, "app");
            string javaw = Path.Combine(appDir, "runtime", "bin", "javaw.exe");
            string versionFile = Path.Combine(appDir, ".version");
            string installed = File.Exists(versionFile) ? File.ReadAllText(versionFile).Trim() : null;
            // Versión más huella del paquete: también se reinstala si cambia el contenido sin cambiar la versión.
            string wanted = AppInfo.Version + "+" + AppInfo.Build;
            string installedVersion = installed == null ? null : installed.Split('+')[0];

            Process running = FindRunning(root);
            if (running != null)
            {
                bool sameCopy = string.Equals(ModulePath(running), javaw, StringComparison.OrdinalIgnoreCase);
                if (sameCopy && installed == wanted)
                {
                    BringToFront(running);
                    return 0;
                }
                DialogResult answer = MessageBox.Show(
                    "RyuClick " + (installedVersion ?? "") + " está abierto.\n\n¿Cerrarlo y actualizar a la versión "
                        + AppInfo.Version + "?", "RyuClick", MessageBoxButtons.YesNo, MessageBoxIcon.Question);
                if (answer != DialogResult.Yes) return 0;
                Stop(running);
            }

            if (installed != wanted)
            {
                Install(root, appDir);
            }
            RemoveLegacyFolders(root);
            EnsureFirewallRule(appDir, javaw);
            Start(appDir, javaw, args);
            return 0;
        }
        catch (Exception e)
        {
            MessageBox.Show("No se pudo abrir RyuClick:\n\n" + e.Message, "RyuClick",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
            return 1;
        }
    }

    // ---- Instalación ----

    static void Install(string root, string appDir)
    {
        Directory.CreateDirectory(root);
        // Se descomprime aparte y se cambia al final: un corte a mitad no deja una copia rota.
        string fresh = appDir + ".new";
        string old = appDir + ".old";
        DeleteIfExists(fresh);
        DeleteIfExists(old);
        using (Stream zip = Assembly.GetExecutingAssembly().GetManifestResourceStream("app.zip"))
        using (ZipArchive archive = new ZipArchive(zip, ZipArchiveMode.Read))
        {
            archive.ExtractToDirectory(fresh);
        }
        File.WriteAllText(Path.Combine(fresh, ".version"), AppInfo.Version + "+" + AppInfo.Build);
        string firewallMark = Path.Combine(appDir, ".firewall");
        if (File.Exists(firewallMark)) File.Copy(firewallMark, Path.Combine(fresh, ".firewall"));
        if (Directory.Exists(appDir)) Directory.Move(appDir, old);
        Directory.Move(fresh, appDir);
        try { DeleteIfExists(old); } catch (Exception) { }
    }

    // Versiones anteriores a la 1.4 se instalaban en una carpeta por versión (1.2.0, 1.3.0...).
    static void RemoveLegacyFolders(string root)
    {
        foreach (string dir in Directory.GetDirectories(root))
        {
            string name = Path.GetFileName(dir);
            if (name == "app") continue;
            try { Directory.Delete(dir, true); } catch (Exception) { }
        }
    }

    static void DeleteIfExists(string dir)
    {
        if (Directory.Exists(dir)) Directory.Delete(dir, true);
    }

    // ---- Firewall ----

    // Se intenta una sola vez por instalación: la marca .firewall evita repetir la pregunta.
    static void EnsureFirewallRule(string appDir, string javaw)
    {
        string mark = Path.Combine(appDir, ".firewall");
        if (File.Exists(mark)) return;
        string result;
        try
        {
            string script = FirewallScript(javaw);
            ProcessStartInfo info = new ProcessStartInfo("powershell.exe",
                "-NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand "
                    + Convert.ToBase64String(Encoding.Unicode.GetBytes(script)));
            info.Verb = "runas";
            info.UseShellExecute = true;
            info.WindowStyle = ProcessWindowStyle.Hidden;
            using (Process p = Process.Start(info))
            {
                p.WaitForExit(30000);
                result = p.HasExited && p.ExitCode == 0 ? "ok" : "error";
            }
        }
        catch (Win32Exception)
        {
            result = "rechazado"; // El usuario dijo "No" en la ventana de Windows.
        }
        File.WriteAllText(mark, result);
    }

    // Permite UDP de entrada solo a este programa, en redes privadas y de dominio. Antes quita las
    // reglas de bloqueo que Windows creó para este mismo programa (si alguien pulsó "Cancelar").
    static string FirewallScript(string javaw)
    {
        string path = javaw.Replace("'", "''");
        return "$ErrorActionPreference = 'Stop'\n"
            + "$p = '" + path + "'\n"
            + "Get-NetFirewallRule -DisplayName '" + RuleName + "' -ErrorAction SilentlyContinue | Remove-NetFirewallRule\n"
            + "Get-NetFirewallApplicationFilter | Where-Object { $_.Program -ieq $p } | Get-NetFirewallRule |"
            + " Where-Object { $_.Action -eq 'Block' } | Remove-NetFirewallRule\n"
            + "New-NetFirewallRule -DisplayName '" + RuleName + "' -Description 'Permite que el telefono controle"
            + " este PC con RyuClick por la red local' -Direction Inbound -Action Allow -Program $p"
            + " -Protocol UDP -Profile Private,Domain | Out-Null\n";
    }

    // ---- Procesos ----

    static void Start(string appDir, string javaw, string[] args)
    {
        StringBuilder extra = new StringBuilder();
        foreach (string a in args) extra.Append(" \"").Append(a.Replace("\"", "\\\"")).Append('"');
        ProcessStartInfo info = new ProcessStartInfo(javaw,
            "--enable-native-access=ALL-UNNAMED -cp \"" + Path.Combine(appDir, "lib", "*") + "\" "
                + MainClass + extra);
        info.WorkingDirectory = appDir;
        info.UseShellExecute = false;
        Process.Start(info);
    }

    // Cualquier RyuClick instalado por este lanzador, también los de carpetas antiguas por versión.
    static Process FindRunning(string root)
    {
        string prefix = root.TrimEnd('\\') + "\\";
        foreach (Process p in Process.GetProcessesByName("javaw"))
        {
            string path = ModulePath(p);
            if (path != null && path.StartsWith(prefix, StringComparison.OrdinalIgnoreCase)) return p;
        }
        return null;
    }

    static string ModulePath(Process p)
    {
        try { return p.MainModule.FileName; } catch (Exception) { return null; }
    }

    static void BringToFront(Process p)
    {
        IntPtr hwnd = p.MainWindowHandle;
        if (hwnd == IntPtr.Zero) return;
        ShowWindow(hwnd, 9); // SW_RESTORE
        SetForegroundWindow(hwnd);
    }

    static void Stop(Process p)
    {
        // Primero se pide cerrar la ventana (RyuClick avisa al teléfono); si no responde, se termina.
        p.CloseMainWindow();
        if (!p.WaitForExit(4000))
        {
            p.Kill();
            p.WaitForExit(4000);
        }
        Thread.Sleep(300);
    }
}
