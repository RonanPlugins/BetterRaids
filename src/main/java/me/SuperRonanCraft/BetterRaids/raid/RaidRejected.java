package me.SuperRonanCraft.BetterRaids.raid;

/** Expected gameplay rejection, mapped to language keys by the command runtime. */
final class RaidRejected extends Exception {
    enum Reason {
        BUSY, COOLDOWN, SHIELDED, CLAIM_BUSY, NO_RAID, NO_INVITE, INVITED,
        NOT_LEADER, PREPARATION_ENDED, TEAM_FULL, INVALID_TARGET, NO_DEFENDER, NOT_DEFENDER, NOT_OWNER
    }

    final Reason reason;
    final long seconds;

    RaidRejected(Reason reason) { this(reason, 0); }
    RaidRejected(Reason reason, long seconds) {
        super(reason.name());
        this.reason = reason;
        this.seconds = seconds;
    }
}
