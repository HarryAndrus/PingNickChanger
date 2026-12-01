package com.example.mymod.modules.pings;

/**
 * Compile-time stand-in for the CosmicSky modpack's ping record, so the beam-colour mixin can call it.
 * Only the methods the mixin uses are declared. This class is never packaged into the jar:
 * at runtime the modpack's real class is used.
 */
public class Ping {
    public String world() { throw new AssertionError(); }
    public String player() { throw new AssertionError(); }
}
