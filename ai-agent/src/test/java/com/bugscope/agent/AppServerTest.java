package com.bugscope.agent;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AppServerTest {

    @Test
    void skipsBusyPort() throws IOException {
        try (ServerSocket busy = new ServerSocket(0)) {
            int port = AppServer.findFreePort(busy.getLocalPort());

            assertTrue(port > busy.getLocalPort(), "dolu port atlanmali");
        }
    }
}
