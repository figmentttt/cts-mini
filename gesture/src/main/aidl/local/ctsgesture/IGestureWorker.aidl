package local.ctsgesture;
interface IGestureWorker {
    String start(IBinder owner) = 1;
    void stop() = 2;
    String status() = 3;
    void setAllowed(boolean allowed) = 4;
    void destroy() = 16777114;
}
