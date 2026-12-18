package com.grape.play.wiim.control;

/** Outcome of one control command. OK = device answered "OK"; UNSUPPORTED = "unknown command" (remembered, not retried); FAILED = "Failed"/unexpected body; UNREACHABLE = transport error. */
public enum WiiMCommandResult { OK, UNSUPPORTED, FAILED, UNREACHABLE }
