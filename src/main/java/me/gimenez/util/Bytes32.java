package me.gimenez.util;

import java.nio.ByteBuffer;
import java.util.UUID;

public final class Bytes32 {
    private Bytes32() {}
    public static byte[] of(UUID uuid) {
        return ByteBuffer.allocate(32).putLong(uuid.getMostSignificantBits())
                .putLong(uuid.getLeastSignificantBits()).array();
    }
}
