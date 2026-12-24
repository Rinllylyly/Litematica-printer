package com.rinllylyly.litematicaprinter.print;

import net.minecraft.util.hit.BlockHitResult;

/** A click, and the look angles, that produce the wanted block state. */
public record Placement(BlockHitResult hit, float yaw, float pitch) {}
