package com.projectwilderness.client.hud;

/** Latest survival values received from the server. */
public final class ClientSurvival {
    private ClientSurvival() {
    }

    public static float thirst = 20f;
    public static float bodyTemp = 37f;
    public static float fatigue = 0f;
    public static boolean bleeding;
    public static float ambient = 20f;
    public static boolean received;
}
