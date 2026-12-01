package de.lardtom.washdown.platform;

public final class ClientServices {
    public static final ClientPlatform PLATFORM = Services.load(ClientPlatform.class);

    private ClientServices() {
    }
}
