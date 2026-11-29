package com.cronos.tryon.application.port.out;

/** A JPEG ready to be stored, with its dimensions in pixels. */
public record EncodedImage(byte[] data, int width, int height) {}
