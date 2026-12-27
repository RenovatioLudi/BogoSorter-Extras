package gtnhqol.bogosorter.neoforge;

import gtnhqol.bogosorter.client.Client;

/** Keeps the client classes out of the registration code a dedicated server runs. */
final class ClientHandlers {

    private ClientHandlers() {
    }

    static void receive(byte[] data) {
        Client.receive(data);
    }
}
