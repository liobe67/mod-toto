package fr.pnj;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** L'escouade d'un joueur. Les PNJ sont des mannequins vanilla pilotés par le serveur. */
public class Squad {
    enum Mode { STOP, FORMATION, SUIVRE, IMITER, PASSIF, ATTAQUE, TOUTDROIT }

    private static final class Npc {
        final UUID id = UUID.randomUUID();
        int cooldown, wanderTicks;
        Vec3 wander;
        double vx, vz;                 // élan actuel
        int delay, rest, crouch, jumpIn = -1, glance;
        float glanceYaw;
        final double pace = 0.92 + Math.random() * 0.16;   // chacun sa vitesse
    }

    private static final Map<UUID, Squad> SQUADS = new HashMap<>();
    private static final Random RANDOM = new Random();
    // Comptes dont le skin est téléchargé par le jeu (ajoute les pseudos que tu veux)
    private static final String[] SKINS = {"Notch", "jeb_", "Dinnerbone", "Grumm", "Searge",
            "MHF_Steve", "MHF_Alex", "Marc", "C418", "Technoblade"};
    private static final String[] PREFIXES = {"Dark", "Super", "Mega", "Petit", "Sir", "Pixel", "Turbo", "Lord"};
    private static final String[] SUFFIXES = {"Loup", "Creeper", "Renard", "Mineur", "Dragon", "Panda", "Ninja", "Golem"};

    private final UUID owner;
    private final List<Npc> npcs = new ArrayList<>();
    private Mode mode = Mode.STOP;
    private Mode prepared = Mode.FORMATION;
    private String formation = "ligne";
    private String leader;          // joueur à suivre / imiter
    private String target;          // cible PvP, null = monstres
    private Vec3 lastLeaderPos;
    private Vec3 home = Vec3.ZERO;  // centre de la balade et de la formation sur place
    private float homeYaw;
    private float straightYaw;      // direction de « tout droit »
    private boolean crouched;       // ordre « accroupissez-vous »

    private Squad(ServerPlayer player) {
        owner = player.getUUID();
        leader = player.getGameProfile().name();
    }

    static Squad of(ServerPlayer player) {
        return SQUADS.computeIfAbsent(player.getUUID(), id -> new Squad(player));
    }

    String spawn(ServerPlayer player, int count, String shape) {
        MinecraftServer server = player.level().getServer();
        remove(server);
        setFormation(shape);
        mode = Mode.STOP;
        home = player.position();
        homeYaw = player.getYRot();
        String dimension = player.level().dimension().identifier().toString();
        for (int i = 0; i < count; i++) {
            Npc npc = new Npc();
            Vec3 pos = slot(home, homeYaw, i, count);
            long hi = npc.id.getMostSignificantBits(), lo = npc.id.getLeastSignificantBits();
            String name = pick(PREFIXES) + pick(SUFFIXES) + RANDOM.nextInt(100);
            String command = String.format(Locale.ROOT,
                "execute in %s run summon minecraft:mannequin %.2f %.2f %.2f {UUID:[I;%d,%d,%d,%d],"
                + "Tags:[\"pnj_mod\"],profile:\"%s\",CustomName:\"%s\",CustomNameVisible:1b,"
                + "hide_description:1b,Rotation:[%.1ff,0.0f],"
                + "equipment:{mainhand:{id:\"minecraft:iron_sword\",count:1}}}",
                dimension, pos.x, pos.y, pos.z,
                (int) (hi >> 32), (int) hi, (int) (lo >> 32), (int) lo,
                pick(SKINS), name, homeYaw);
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
            npcs.add(npc);
        }
        return count + " PNJ (" + formation + "). Ils attendent un ordre à voix haute.";
    }

    private static String pick(String[] values) {
        return values[RANDOM.nextInt(values.length)];
    }

    String setFormation(String shape) {
        formation = List.of("ligne", "colonne", "carre", "cercle", "triangle").contains(shape) ? shape : "ligne";
        return "Forme : " + formation;
    }

    String setLeader(String name) { leader = name; lastLeaderPos = null; return "Joueur désigné : " + name; }

    String setTarget(String name) {
        target = name.equalsIgnoreCase("monstres") ? null : name;
        return "Cible PvP : " + (target == null ? "monstres" : target);
    }

    private static Mode parse(String word) {
        try { return Mode.valueOf(word.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { return null; }
    }

    String prepare(String word) {
        Mode m = parse(word);
        if (m == null || m == Mode.STOP) return "Mode inconnu";
        prepared = m;
        return "Mode préparé : " + word + ". Dis « allez » pour le lancer.";
    }

    String order(String word) {
        switch (word) {
            case "accroupi" -> { crouched = true; return "Accroupis !"; }
            case "debout" -> { crouched = false; return "Debout !"; }
            case "saut" -> {
                npcs.forEach(n -> n.jumpIn = 2 + RANDOM.nextInt(8));
                return "Sautez !";
            }
        }
        Mode m = word.equals("go") ? prepared : parse(word);
        if (m == null) return "Ordre inconnu";
        mode = m;
        lastLeaderPos = null;
        if (m == Mode.STOP) crouched = false;
        for (Npc n : npcs) {
            n.delay = m == Mode.STOP || m == Mode.IMITER ? 0 : 3 + RANDOM.nextInt(10);
            n.rest = 0;
            n.wander = null;
        }
        return "Ordre reçu : " + m.name().toLowerCase(Locale.ROOT);
    }

    /** À appeler avant order("toutdroit") : ils partent dans la direction où tu regardes. */
    void aim(ServerPlayer player) { straightYaw = player.getYRot(); }

    /** Position du PNJ numéro i, relative au centre et à l'orientation donnés. */
    private Vec3 slot(Vec3 center, float yaw, int i, int count) {
        double right = 0, back = 2;
        switch (formation) {
            case "colonne" -> back = 2 + i * 1.5;
            case "carre" -> {
                int side = (int) Math.ceil(Math.sqrt(count));
                right = (i % side - (side - 1) / 2.0) * 1.5;
                back = 2 + (i / side) * 1.5;
            }
            case "cercle" -> {
                double radius = Math.max(2.5, count * 1.5 / (2 * Math.PI));
                double angle = 2 * Math.PI * i / count;
                right = Math.cos(angle) * radius;
                back = Math.sin(angle) * radius;
            }
            case "triangle" -> {
                int row = (int) ((Math.sqrt(8.0 * i + 1) - 1) / 2);
                right = (i - row * (row + 1) / 2 - row / 2.0) * 1.5;
                back = 2 + row * 1.5;
            }
            default -> right = (i - (count - 1) / 2.0) * 1.5;
        }
        double r = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(r), 0, Math.cos(r));
        Vec3 side = new Vec3(-Math.cos(r), 0, -Math.sin(r));
        return center.add(side.scale(right)).subtract(forward.scale(back));
    }

    static void tickAll(MinecraftServer server) {
        SQUADS.values().forEach(s -> s.tick(server));
    }

    private void tick(MinecraftServer server) {
        ServerPlayer lead = server.getPlayerList().getPlayerByName(leader);
        Vec3 delta = Vec3.ZERO;
        if (lead != null) {
            if (lastLeaderPos != null) delta = lead.position().subtract(lastLeaderPos);
            if (delta.length() > 4) delta = Vec3.ZERO; // téléportation
            lastLeaderPos = lead.position();
        }
        for (int i = 0; i < npcs.size(); i++) {
            Npc data = npcs.get(i);
            LivingEntity npc = find(server, data.id);
            if (npc == null || !npc.isAlive()) continue;
            if (data.cooldown > 0) data.cooldown--;
            ServerLevel level = (ServerLevel) npc.level();
            boolean sameLevel = lead != null && lead.level() == level;

            npc.setSprinting(false);
            if (data.jumpIn >= 0 && data.jumpIn-- == 0 && npc.onGround()) jump(npc);
            if (mode != Mode.IMITER) {
                if (data.crouch > 0) data.crouch--;
                boolean down = crouched || data.crouch / 4 % 2 == 1; // petits coups de Maj pour saluer
                npc.setPose(down ? Pose.CROUCHING : Pose.STANDING);
            }
            if (mode == Mode.FORMATION || mode == Mode.SUIVRE || mode == Mode.ATTAQUE) {
                LivingEntity enemy = enemyFor(server, level, npc);
                if (enemy != null) { fight(level, data, npc, enemy); continue; }
            }
            if (data.delay > 0) { data.delay--; halt(data, npc); continue; }
            switch (mode) {
                case STOP -> { halt(data, npc); look(data, npc); }
                case FORMATION -> {
                    if (walk(data, npc, slot(home, homeYaw, i, npcs.size()), 0.21)) turn(npc, homeYaw, 0);
                }
                case SUIVRE, ATTAQUE -> {
                    if (!sameLevel) { halt(data, npc); continue; }
                    Vec3 goal = slot(lead.position(), lead.getYRot(), i, npcs.size());
                    boolean far = npc.position().distanceTo(goal) > 4;
                    npc.setSprinting(far);
                    if (walk(data, npc, goal, far ? 0.29 : 0.22)) look(data, npc);
                    else if (far && npc.onGround() && RANDOM.nextInt(30) == 0) jump(npc);
                }
                case TOUTDROIT -> {
                    double r = Math.toRadians(straightYaw);
                    walk(data, npc, npc.position().add(-Math.sin(r) * 4, 0, Math.cos(r) * 4), 0.21);
                }
                case IMITER -> { if (sameLevel) mimic(npc, lead, delta); else halt(data, npc); }
                case PASSIF -> wander(data, npc);
            }
        }
    }

    private static LivingEntity find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e instanceof LivingEntity living) return living;
        }
        return null;
    }

    private static boolean isNpc(Entity e) {
        return SQUADS.values().stream().anyMatch(s -> s.npcs.stream().anyMatch(n -> n.id.equals(e.getUUID())));
    }

    private LivingEntity enemyFor(MinecraftServer server, ServerLevel level, LivingEntity npc) {
        // Riposte contre celui qui vient de le frapper (jamais le propriétaire ni un autre PNJ)
        LivingEntity hitter = npc.getLastHurtByMob();
        if (valid(hitter, npc) && !hitter.getUUID().equals(owner)) return hitter;
        if (mode != Mode.ATTAQUE) return null;
        if (target != null) {
            ServerPlayer p = server.getPlayerList().getPlayerByName(target);
            return valid(p, npc) ? p : null;
        }
        return level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(16),
                        e -> e instanceof Enemy && e.isAlive())
                .stream().min(Comparator.comparingDouble(npc::distanceToSqr)).orElse(null);
    }

    private static boolean valid(LivingEntity e, LivingEntity npc) {
        if (e == null || !e.isAlive() || e.level() != npc.level() || isNpc(e)) return false;
        if (e instanceof ServerPlayer p && (p.isCreative() || p.isSpectator())) return false;
        return npc.distanceToSqr(e) < 32 * 32;
    }

    /** PvP : sprint, déplacements latéraux, coups critiques sautés, délai entre les coups. */
    private void fight(ServerLevel level, Npc data, LivingEntity npc, LivingEntity enemy) {
        Vec3 to = enemy.position().subtract(npc.position());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(enemy.getEyeY() - npc.getEyeY(), flat));
        boolean hurt = npc.getHealth() < 7;
        if (flat > 3 && !hurt) {
            npc.setSprinting(true);
            walk(data, npc, enemy.position(), 0.29);
            if (flat > 5 && npc.onGround() && RANDOM.nextInt(15) == 0) jump(npc);
        } else {
            Vec3 dir = new Vec3(to.x, 0, to.z).normalize();
            double turn = (data.id.hashCode() + npc.tickCount / 30) % 2 == 0 ? 0.12 : -0.12;
            double approach = hurt && data.cooldown > 0 ? -0.2 : flat > 2.2 ? 0.12 : -0.08;
            npc.setDeltaMovement(dir.x * approach - dir.z * turn,
                    npc.getDeltaMovement().y, dir.z * approach + dir.x * turn);
        }
        face(npc, yaw, pitch);
        if (data.cooldown == 0 && npc.distanceTo(enemy) <= 3.2 && npc.hasLineOfSight(enemy)) {
            boolean critical = !npc.onGround() && npc.getDeltaMovement().y < 0;
            swing(npc, InteractionHand.MAIN_HAND);
            enemy.hurtServer(level, level.damageSources().mobAttack(npc), critical ? 9f : 6f);
            data.cooldown = 12 + RANDOM.nextInt(4);
        } else if (data.cooldown == 6 && flat < 3 && npc.onGround() && RANDOM.nextBoolean()) {
            jump(npc);
        }
    }

    /** Reproduit déplacement, regard, accroupissement, saut et objet tenu. */
    private static void mimic(LivingEntity npc, ServerPlayer lead, Vec3 delta) {
        npc.setDeltaMovement(delta.x, npc.getDeltaMovement().y, delta.z);
        if (delta.y > 0.2 && npc.onGround()) jump(npc);
        face(npc, lead.getYRot(), lead.getXRot());
        npc.setPose(lead.isShiftKeyDown() ? Pose.CROUCHING : Pose.STANDING);
        if (!net.minecraft.world.item.ItemStack.matches(npc.getMainHandItem(), lead.getMainHandItem()))
            npc.setItemSlot(EquipmentSlot.MAINHAND, lead.getMainHandItem().copy());
    }

    private void wander(Npc data, LivingEntity npc) {
        if (data.rest > 0) { data.rest--; halt(data, npc); look(data, npc); return; }
        if (data.wander == null || --data.wanderTicks <= 0) {
            data.wander = home.add(RANDOM.nextInt(17) - 8, 0, RANDOM.nextInt(17) - 8);
            data.wanderTicks = 200;
        }
        if (walk(data, npc, data.wander, 0.15)) {
            data.wander = null;
            data.rest = 30 + RANDOM.nextInt(100);
            if (RANDOM.nextInt(5) == 0) data.crouch = 16;
            if (RANDOM.nextInt(6) == 0) swing(npc, InteractionHand.MAIN_HAND);
        } else if (npc.onGround() && RANDOM.nextInt(200) == 0) jump(npc);
    }

    /** À l'arrêt : regarde le joueur proche, sinon jette des coups d'œil autour (sans se déplacer). */
    private static void look(Npc data, LivingEntity npc) {
        if (--data.glance <= 0) {
            data.glance = 40 + RANDOM.nextInt(80);
            data.glanceYaw = npc.getYRot() + RANDOM.nextInt(101) - 50;
        }
        Player near = npc.level().getNearestPlayer(npc, 6);
        float yaw = data.glanceYaw, pitch = 0;
        if (near != null) {
            double dx = near.getX() - npc.getX(), dz = near.getZ() - npc.getZ();
            yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            pitch = (float) -Math.toDegrees(Math.atan2(near.getEyeY() - npc.getEyeY(), Math.sqrt(dx * dx + dz * dz)));
        }
        npc.setYHeadRot(Mth.approachDegrees(npc.getYHeadRot(), yaw, 6));
        npc.setXRot(Mth.approachDegrees(npc.getXRot(), pitch, 4));
    }

    /** Marche droit vers le but, avec élan ; saute les obstacles et s'arrête au bord du vide. */
    private boolean walk(Npc data, LivingEntity npc, Vec3 goal, double speed) {
        double dx = goal.x - npc.getX(), dz = goal.z - npc.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < 0.35) { halt(data, npc); return true; }
        double step = Math.min(speed * data.pace * (crouched ? 0.35 : 1), dist);
        double nx = dx / dist, nz = dz / dist;
        if (npc.onGround() && npc.level().noCollision(npc.getBoundingBox().move(nx, -3, nz))) {
            halt(data, npc);
            return false;
        }
        data.vx += (nx * step - data.vx) * 0.35;
        data.vz += (nz * step - data.vz) * 0.35;
        npc.setDeltaMovement(data.vx, npc.getDeltaMovement().y, data.vz);
        turn(npc, (float) Math.toDegrees(Math.atan2(-dx, dz)), 0);
        if (npc.horizontalCollision && npc.onGround()) jump(npc);
        return false;
    }

    private static void turn(LivingEntity npc, float yaw, float pitch) {
        face(npc, Mth.approachDegrees(npc.getYRot(), yaw, 18), Mth.approachDegrees(npc.getXRot(), pitch, 8));
    }

    private static void jump(LivingEntity npc) {
        Vec3 v = npc.getDeltaMovement();
        npc.setDeltaMovement(v.x, 0.42, v.z);
    }

    private static void halt(Npc data, LivingEntity npc) {
        data.vx = 0;
        data.vz = 0;
        npc.setDeltaMovement(0, npc.getDeltaMovement().y, 0);
    }

    private static void face(LivingEntity npc, float yaw, float pitch) {
        npc.setYRot(yaw);
        npc.setXRot(pitch);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
    }

    private static void swing(LivingEntity npc, InteractionHand hand) {
        npc.swing(hand, npc.getItemInHand(hand).getAttackAnimation(), false);
    }

    public static void onPlayerSwing(ServerPlayer player, InteractionHand hand) {
        String name = player.getGameProfile().name();
        for (Squad s : SQUADS.values()) {
            if (s.mode != Mode.IMITER || !name.equalsIgnoreCase(s.leader)) continue;
            for (Npc n : s.npcs) {
                LivingEntity npc = find(player.level().getServer(), n.id);
                if (npc != null) swing(npc, hand);
            }
        }
    }

    String remove(MinecraftServer server) {
        for (Npc n : npcs) {
            LivingEntity npc = find(server, n.id);
            if (npc != null) npc.discard();
        }
        npcs.clear();
        mode = Mode.STOP;
        return "PNJ retirés";
    }

    static void removeAll(MinecraftServer server) {
        SQUADS.values().forEach(s -> s.remove(server));
        SQUADS.clear();
    }
}
