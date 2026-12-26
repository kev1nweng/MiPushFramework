package top.trumeet.mipushframework.utils;

import android.os.RemoteException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/** Runs in a process that Shizuku starts with the shell (or root) identity, not in the app. */
public class ShizukuShellService extends IShizukuShell.Stub {
    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public String exec(String command) throws RemoteException {
        try {
            Process process = new ProcessBuilder("sh", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            process.getOutputStream().close();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                }
            }
            return output.toString().trim();
        } catch (IOException e) {
            throw new RemoteException(e.toString());
        }
    }
}
