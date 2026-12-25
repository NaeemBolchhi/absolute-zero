package nb.absolute.zero.backend;

interface IShellService {
    // Reserved transaction ID that Shizuku uses to stop the service.
    void destroy() = 16777114;
    boolean forceStop(String packageName) = 1;
    void sleepScreen() = 2;
}
