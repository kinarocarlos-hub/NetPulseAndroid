package com.onesmus.netpulse;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public class PacketData {
    public final String timestamp;
    public final String protocol;
    public final String sourceIp;
    public final int sourcePort;
    public final String destIp;
    public final int destPort;
    public final int bytes;

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    public PacketData(String protocol, String sourceIp, int sourcePort,
                      String destIp, int destPort, int bytes) {
        this.timestamp  = LocalTime.now().format(FMT);
        this.protocol   = protocol;
        this.sourceIp   = sourceIp;
        this.sourcePort = sourcePort;
        this.destIp     = destIp;
        this.destPort   = destPort;
        this.bytes      = bytes;
    }
}
