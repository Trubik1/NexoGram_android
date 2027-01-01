package com.radolyn.ayugram.nexogram;

/** UI-thread state of one track. Never retry a failed or undecodable thumbnail in a loop. */
final class NexogramCoverRequest {
    enum Step { CHECK_CACHE, DOWNLOAD, READ_DOWNLOAD, EMBEDDED, FINISHED, CANCELLED }

    final int account;
    final String fileName;
    private Step step = Step.CHECK_CACHE;

    NexogramCoverRequest(int account, String fileName) {
        this.account = account;
        this.fileName = fileName == null ? "" : fileName;
    }

    Step step() { return step; }

    /** Returns true exactly once if the decoded accent belongs to a still-live request. */
    boolean decoded(int accent) {
        if (step != Step.CHECK_CACHE && step != Step.READ_DOWNLOAD && step != Step.EMBEDDED) return false;
        if (accent != 0) {
            step = Step.FINISHED;
            return true;
        }
        if (step == Step.CHECK_CACHE && !fileName.isEmpty()) {
            step = Step.DOWNLOAD;
        } else {
            step = step == Step.EMBEDDED ? Step.FINISHED : Step.EMBEDDED;
        }
        return false;
    }

    boolean onFile(int sourceAccount, String name, boolean loaded) {
        if (step != Step.DOWNLOAD || sourceAccount != account || !fileName.equals(name)) return false;
        step = loaded ? Step.READ_DOWNLOAD : Step.EMBEDDED;
        return true;
    }

    void cancel() { step = Step.CANCELLED; }
}
