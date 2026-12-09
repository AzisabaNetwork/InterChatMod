package net.azisaba.interchatmod.common;

import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public final class VerificationApproval {
    private VerificationApproval() {
    }

    public static @Nullable String exchangeCode(boolean answered, boolean authenticating, boolean encrypted,
                                                Object[] arguments, Function<Object, String> readCode) {
        if (!answered || !authenticating || !encrypted || arguments.length != 1) {
            InterChatMod.LOGGER.info(
                    "InterChat invalid_approval (expected true, true, true, 1): queryAnswered={}, authenticationStarted={}, encrypted={}, argumentCount={}",
                    answered, authenticating, encrypted, arguments.length);
            return null;
        }

        String code = readCode.apply(arguments[0]);
        if (!InterChatSession.isToken(code)) {
            InterChatMod.LOGGER.info("InterChat invalid_approval: invalid exchange code format");
            return null;
        }
        return code;
    }
}
