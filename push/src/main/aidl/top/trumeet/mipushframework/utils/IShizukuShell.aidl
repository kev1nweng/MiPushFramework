package top.trumeet.mipushframework.utils;

interface IShizukuShell {
    /** Transaction code reserved by Shizuku for ending the service process. */
    void destroy() = 16777114;

    /** Runs the command and returns its combined standard output and error. */
    String exec(String command) = 1;
}
