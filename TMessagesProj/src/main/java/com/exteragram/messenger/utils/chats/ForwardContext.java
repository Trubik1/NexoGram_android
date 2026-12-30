/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.utils.chats;

import android.os.Bundle;

import org.telegram.messenger.MessageObject;

import java.util.ArrayList;

public interface ForwardContext {
    String FORWARD_NOQUOTE = "forward_noquote";

    ForwardParams getForwardParams();

    ArrayList<MessageObject> getForwardingMessages();

    default void setForwardParams(boolean noQuote) {
        getForwardParams().set(noQuote);
    }

    default boolean isForwardNoQuote() {
        return getForwardParams().resolve(com.radolyn.ayugram.nexogram.NexogramConfig.isHideAuthorOnForward());
    }

    default void writeForwardParams(Bundle args) {
        if (args == null) {
            return;
        }
        args.putBoolean(FORWARD_NOQUOTE, isForwardNoQuote());
    }

    default void readForwardParams(Bundle args) {
        if (args == null || !args.containsKey(FORWARD_NOQUOTE)) {
            getForwardParams().clear();
            return;
        }
        setForwardParams(args.getBoolean(FORWARD_NOQUOTE));
    }

    class ForwardParams {
        public boolean noQuote;
        private Boolean override;

        public void set(boolean noQuote) {
            this.noQuote = noQuote;
            this.override = noQuote;
        }

        public boolean hasChoice() {
            return override != null || noQuote;
        }

        public boolean resolve(boolean defaultNoQuote) {
            return override != null ? override : noQuote || defaultNoQuote;
        }

        public void clear() {
            override = null;
            noQuote = false;
        }

        public boolean consume(boolean defaultNoQuote) {
            boolean result = resolve(defaultNoQuote);
            clear();
            return result;
        }
    }
}
