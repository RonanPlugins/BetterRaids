package me.SuperRonanCraft.BetterRaids.raid;

import me.SuperRonanCraft.BetterRaids.claims.ClaimKey;
import me.SuperRonanCraft.BetterRaids.claims.ClaimSnapshot;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static me.SuperRonanCraft.BetterRaids.raid.RaidRejected.Reason.*;

/** Gameplay state machine, called only under the runtime's serialization lock. No Bukkit operations. */
final class RaidEngine {
    private final RaidLedger ledger;
    private final Map<UUID, RaidSession> raids = new LinkedHashMap<>();

    RaidEngine(RaidLedger ledger) { this.ledger = ledger; }

    List<RaidSession> all() { return new ArrayList<>(raids.values()); }
    RaidSession byId(UUID id) { return raids.get(id); }

    RaidSession participating(UUID actor) {
        for (RaidSession raid : raids.values())
            if (raid.attackers.containsKey(actor) || raid.defenders.containsKey(actor)) return raid;
        return null;
    }

    RaidSession invitation(UUID actor) {
        for (RaidSession raid : raids.values())
            if (raid.invitations.contains(actor)) return raid;
        return null;
    }

    RaidSession target(ClaimKey key) {
        for (RaidSession raid : raids.values())
            if (raid.target.key().equals(key)) return raid;
        return null;
    }

    RaidSession requireParticipation(UUID actor) throws RaidRejected {
        RaidSession raid = participating(actor);
        if (raid == null) throw new RaidRejected(NO_RAID);
        return raid;
    }

    RaidSession requireInvitation(UUID actor) throws RaidRejected {
        RaidSession raid = invitation(actor);
        if (raid == null) throw new RaidRejected(NO_INVITE);
        return raid;
    }

    RaidSession start(RaidActor actor, RaidAnchor anchor, ClaimSnapshot target, RaidSettings settings, long now)
            throws RaidRejected, IOException {
        requireFree(actor.id);
        requireCooldown(actor.id, now);
        if (target(target.key()) != null) throw new RaidRejected(CLAIM_BUSY);
        long shield = ledger.shield(target.key());
        if (shield > now) throw new RaidRejected(SHIELDED, seconds(shield - now));
        if (!actor.id.equals(target.actor()) || !anchor.world.equals(target.key().worldId())
                || !RaidTargetPolicy.eligible(target, settings) || target.distance(anchor.x, anchor.z) <= 0
                || target.distance(anchor.x, anchor.z) > settings.startDistance)
            throw new RaidRejected(INVALID_TARGET);
        RaidSession raid = new RaidSession(actor, anchor, target, settings, now);
        ledger.reserveAttacker(actor.id, raid.ends + settings.cooldown * 1000L, now);
        clearInvitation(actor.id);
        raids.put(raid.id, raid);
        return raid;
    }

    RaidSession invite(UUID leader, UUID invitee, long now) throws RaidRejected {
        RaidSession raid = requireParticipation(leader);
        if (!raid.leader.id.equals(leader)) throw new RaidRejected(NOT_LEADER);
        requirePreparation(raid, now);
        requireFree(invitee);
        requireCooldown(invitee, now);
        if (invitation(invitee) != null) throw new RaidRejected(INVITED);
        if (raid.attackers.size() + raid.invitations.size() >= raid.settings.maxAttackers)
            throw new RaidRejected(TEAM_FULL);
        raid.invitations.add(invitee);
        return raid;
    }

    RaidSession accept(RaidActor actor, ClaimSnapshot fresh, long now) throws RaidRejected, IOException {
        RaidSession raid = requireInvitation(actor.id);
        requirePreparation(raid, now);
        requireFree(actor.id);
        requireCooldown(actor.id, now);
        if (!validAttacker(raid, fresh, actor.id)) throw new RaidRejected(INVALID_TARGET);
        if (raid.attackers.size() >= raid.settings.maxAttackers) throw new RaidRejected(TEAM_FULL);
        ledger.reserveAttacker(actor.id, raid.ends + raid.settings.cooldown * 1000L, now);
        raid.invitations.remove(actor.id);
        raid.attackers.put(actor.id, actor);
        raid.knownParticipants.put(actor.id, actor);
        raid.rosterChanged();
        return raid;
    }

    RaidSession decline(UUID actor) throws RaidRejected {
        RaidSession raid = requireInvitation(actor);
        raid.invitations.remove(actor);
        return raid;
    }

    void defend(RaidSession raid, RaidActor actor, ClaimSnapshot fresh, long now) throws RaidRejected {
        requireFree(actor.id);
        if (byId(raid.id) != raid || now >= raid.ends) throw new RaidRejected(NO_RAID);
        if (fresh == null || !fresh.actor().equals(actor.id) || !RaidTargetPolicy.sameOwners(raid.target, fresh)
                || !RaidTargetPolicy.defending(fresh)) throw new RaidRejected(NOT_DEFENDER);
        clearInvitation(actor.id);
        raid.defenders.put(actor.id, actor);
        raid.knownParticipants.put(actor.id, actor);
        raid.rosterChanged();
    }

    boolean validAttacker(RaidSession raid, ClaimSnapshot fresh, UUID actor) {
        return fresh != null && fresh.actor().equals(actor) && RaidTargetPolicy.sameOwners(raid.target, fresh)
                && RaidTargetPolicy.eligible(fresh, raid.settings)
                && fresh.distance(raid.anchor.x, raid.anchor.z) > 0
                && fresh.distance(raid.anchor.x, raid.anchor.z) <= raid.settings.startDistance;
    }

    void activate(RaidSession raid, long now) throws IOException {
        if (raid.phase != RaidSession.Phase.PREPARING || now < raid.preparationEnds || now >= raid.ends)
            throw new IllegalStateException("Invalid activation");
        ledger.reserveShield(raid.target.key(), raid.ends + raid.settings.shield * 1000L, now);
        raid.invitations.clear();
        raid.phase = RaidSession.Phase.ACTIVE;
    }

    /** A complete observation may advance a live objective only before the raid deadline. */
    RaidSession.End advanceObjective(RaidSession raid, int attackers, int defenders, boolean complete, long now) {
        if (byId(raid.id) != raid || raid.phase != RaidSession.Phase.ACTIVE) return null;
        if (now >= raid.ends) return raid.timeout();
        raid.objective.advance(attackers, defenders, complete);
        switch (raid.objective.outcome()) {
            case ATTACKERS_WIN: return RaidSession.End.OBJECTIVE_ATTACKERS_WON;
            case DEFENDERS_WIN: return RaidSession.End.OBJECTIVE_DEFENDERS_WON;
            default: return null;
        }
    }

    /**
     * Only the runtime's validated combat events call this. Retain losses for known
     * participants who left between an entity-owned event and global processing.
     */
    boolean recordLoss(RaidSession raid, UUID actor, long occurredAt, long now) {
        if (byId(raid.id) != raid || raid.phase != RaidSession.Phase.ACTIVE
                || !raid.settings.combatEnabled || raid.settings.deathLimit == 0
                || occurredAt < raid.preparationEnds || occurredAt >= raid.ends || now >= raid.ends
                || !raid.knownParticipants.containsKey(actor) || raid.eliminated(actor)) return false;
        raid.losses.put(actor, raid.losses(actor) + 1);
        // Invalidate any position sample from before a death or disconnect.
        raid.rosterChanged();
        return true;
    }

    void leave(RaidSession raid, UUID actor) {
        if (raid.leader.id.equals(actor)) throw new IllegalArgumentException("Leader must end the raid");
        raid.attackers.remove(actor);
        raid.defenders.remove(actor);
        raid.rosterChanged();
        // A departing attacker's persisted reservation stays in force to prevent leave/rejoin abuse.
    }

    void end(RaidSession raid, long now) throws IOException {
        if (byId(raid.id) != raid) return;
        ledger.finish(raid, now);
        raids.remove(raid.id);
        raid.invitations.clear();
    }

    /** Storage failure: discard sessions, retaining the last safely persisted restrictions. */
    void abandonAll() { raids.clear(); }

    private void clearInvitation(UUID actor) {
        RaidSession invited = invitation(actor);
        if (invited != null) invited.invitations.remove(actor);
    }

    private void requireFree(UUID actor) throws RaidRejected {
        if (participating(actor) != null) throw new RaidRejected(BUSY);
    }

    private void requireCooldown(UUID actor, long now) throws RaidRejected {
        long cooldown = ledger.cooldown(actor);
        if (cooldown > now) throw new RaidRejected(COOLDOWN, seconds(cooldown - now));
    }

    private void requirePreparation(RaidSession raid, long now) throws RaidRejected {
        if (raid.phase != RaidSession.Phase.PREPARING || now >= raid.preparationEnds)
            throw new RaidRejected(PREPARATION_ENDED);
    }

    private long seconds(long millis) { return (millis + 999) / 1000; }
}
