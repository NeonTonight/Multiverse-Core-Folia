package org.mvplugins.multiverse.core.teleportation;

import co.aikar.commands.BukkitCommandIssuer;
import com.dumptruckman.minecraft.util.Logging;
import io.vavr.control.Either;
import io.vavr.control.Try;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mvplugins.multiverse.core.MultiverseCore;
import org.mvplugins.multiverse.core.destination.DestinationInstance;
import org.mvplugins.multiverse.core.event.MVTeleportDestinationEvent;
import org.mvplugins.multiverse.core.utils.MultiverseScheduler;
import org.mvplugins.multiverse.core.utils.result.AsyncAttempt;
import org.mvplugins.multiverse.core.utils.result.AsyncAttemptsAggregate;
import org.mvplugins.multiverse.core.utils.result.AttemptsAggregate;
import org.mvplugins.multiverse.core.utils.result.Attempt;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Teleports one or more entity safely to a location.
 */
public final class AsyncSafetyTeleporterAction {

    @NotNull
    private final MultiverseCore multiverseCore;
    private final BlockSafety blockSafety;
    private final TeleportQueue teleportQueue;
    private final PluginManager pluginManager;
    private final MultiverseScheduler scheduler;

    private final @NotNull Either<Location, DestinationInstance<?, ?>> locationOrDestination;
    private boolean checkSafety;
    private PassengerMode passengerMode = PassengerModes.DEFAULT;
    private @Nullable CommandSender teleporter = null;

    AsyncSafetyTeleporterAction(
            @NotNull MultiverseCore multiverseCore,
            @NotNull BlockSafety blockSafety,
            @NotNull TeleportQueue teleportQueue,
            @NotNull PluginManager pluginManager,
            @NotNull MultiverseScheduler scheduler,
            @NotNull Either<Location, DestinationInstance<?, ?>> locationOrDestination) {
        this.multiverseCore = multiverseCore;
        this.blockSafety = blockSafety;
        this.teleportQueue = teleportQueue;
        this.pluginManager = pluginManager;
        this.scheduler = scheduler;
        this.locationOrDestination = locationOrDestination;
        this.checkSafety = locationOrDestination.fold(
                location -> true,
                destination -> destination != null && destination.checkTeleportSafety()
        );
    }

    /**
     * Sets whether to check for safe location before teleport.
     *
     * @param checkSafety Whether to check for safe location
     * @return The same {@link AsyncSafetyTeleporterAction} to be chained
     */
    public AsyncSafetyTeleporterAction checkSafety(boolean checkSafety) {
        this.checkSafety = checkSafety;
        return this;
    }

    /**
     * Sets the passenger mode
     *
     * @param passengerMode The passenger mode
     * @return The same {@link AsyncSafetyTeleporterAction} to be chained
     * 
     * @since 5.1
     */
    @ApiStatus.AvailableSince("5.1")
    public AsyncSafetyTeleporterAction passengerMode(@NotNull PassengerMode passengerMode) {
        this.passengerMode = passengerMode;
        return this;
    }

    /**
     * Sets the teleporter.
     *
     * @param issuer The issuer
     * @return The same {@link AsyncSafetyTeleporterAction} to be chained
     */
    public AsyncSafetyTeleporterAction by(@NotNull BukkitCommandIssuer issuer) {
        return by(issuer.getIssuer());
    }

    /**
     * Sets the teleporter.
     *
     * @param teleporter The teleporter
     * @return The same {@link AsyncSafetyTeleporterAction} to be chained
     */
    public AsyncSafetyTeleporterAction by(@NotNull CommandSender teleporter) {
        this.teleporter = teleporter;
        return this;
    }

    /**
     * Teleport multiple entities
     *
     * @param teleportees The entities to teleport
     * @param <T>   The entity type
     * @return A list of async futures that represent the teleportation result of each entity
     */
    public <T extends Entity> AsyncAttemptsAggregate<Void, TeleportFailureReason> teleport(@NotNull List<T> teleportees) {
        return AsyncAttemptsAggregate.allOfAggregate(teleportees.stream().map(this::teleportSingle).toList());
    }

    /**
     * Teleports one parent entity. Multiple entities may be teleported depending on {@link #passengerMode(PassengerMode)}.
     *
     * @param teleportee The entity to teleport
     * @return A list of async future that represents the teleportation result
     *
     * @since 5.1
     */
    @ApiStatus.AvailableSince("5.1")
    public AsyncAttemptsAggregate<Void, TeleportFailureReason> teleportSingle(@NotNull Entity teleportee) {
        var localTeleporter = this.teleporter == null ? teleportee : this.teleporter;
        String localTeleporterName = localTeleporter.getName();
        String teleporteePlayerName = teleportee instanceof Player player ? player.getName() : null;

        return AsyncAttemptsAggregate.fromFuture(AsyncAttempt.fromAttempt(getLocation(teleportee))
                .mapAsyncAttempt(this::doSafetyCheck)
                .toCompletableFuture()
                .thenCompose(locationAttempt -> {
                    if (locationAttempt.isFailure()) {
                        return CompletableFuture.completedFuture(AttemptsAggregate.allOf(
                                Attempt.<Void, TeleportFailureReason>failure(locationAttempt.getFailureReason())));
                    }
                    return doAsyncTeleportOnEntityThread(
                            teleportee,
                            locationAttempt.get(),
                            localTeleporterName,
                            teleporteePlayerName)
                            .toCompletableFuture();
                }))
                .thenRun(() -> {
                    if (teleporteePlayerName != null) {
                        this.teleportQueue.popFromQueue(teleporteePlayerName);
                    }
                });
    }

    /**
     * Teleports one entity
     *
     * @param teleportee The entity to teleport
     * @return An async future that represents the teleportation result
     *
     * @deprecated Use {@link #teleportSingle(Entity)} instead, as teleport of single entity may result in multiple
     *             teleports due to vehicle and passengers based on {@link #passengerMode(PassengerMode)}.
     */
    @Deprecated(forRemoval = true, since = "5.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "6.0")
    public AsyncAttempt<Void, TeleportFailureReason> teleport(@NotNull Entity teleportee) {
        return AsyncAttempt.fromFuture(teleportSingle(teleportee).toCompletableFuture()
                .thenApply(AttemptsAggregate::getFirstAttemptOrSuccess));
    }

    private Attempt<Location, TeleportFailureReason> getLocation(@NotNull Entity teleportee) {
        return this.locationOrDestination.fold(
                this::parseLocation,
                destination -> parseDestination(teleportee, destination)
        );
    }

    private Attempt<Location, TeleportFailureReason> parseLocation(@Nullable Location location) {
        if (location == null) {
            return Attempt.failure(TeleportFailureReason.NULL_LOCATION);
        }
        //todo: if its a UnloadedWorldLocation, check worldManager if it an unloadedWorld
        return Try.of(() -> location.getWorld().getName())
                .map(ignore -> Attempt.<Location, TeleportFailureReason>success(location))
                .getOrElse(Attempt.failure(TeleportFailureReason.NULL_WORLD));
    }

    private Attempt<Location, TeleportFailureReason> parseDestination(
            @NotNull Entity teleportee, @Nullable DestinationInstance<?, ?> destination) {
        if (destination == null) {
            return Attempt.failure(TeleportFailureReason.NULL_DESTINATION);
        }
        MVTeleportDestinationEvent event = new MVTeleportDestinationEvent(destination, teleportee, teleporter);
        this.pluginManager.callEvent(event);
        if (event.isCancelled()) {
            return Attempt.failure(TeleportFailureReason.EVENT_CANCELLED);
        }
        return parseLocation(destination.getLocation(teleportee).getOrNull());
    }

    private AsyncAttempt<Location, TeleportFailureReason> doSafetyCheck(@NotNull Location location) {
        if (!this.checkSafety) {
            return AsyncAttempt.fromAttempt(Attempt.success(location));
        }

        CompletableFuture<Attempt<Location, TeleportFailureReason>> future = new CompletableFuture<>();
        try {
            scheduler.runRegion(location, () -> {
                try {
                    Location safeLocation = blockSafety.findSafeSpawnLocation(location);
                    future.complete(safeLocation == null
                            ? Attempt.failure(TeleportFailureReason.UNSAFE_LOCATION)
                            : Attempt.success(safeLocation));
                } catch (Throwable throwable) {
                    Logging.warning("Failed to check teleport safety at %s: %s", location, throwable.getMessage());
                    throwable.printStackTrace();
                    future.complete(Attempt.failure(TeleportFailureReason.TELEPORT_FAILED_EXCEPTION));
                }
            });
        } catch (Throwable throwable) {
            Logging.warning("Failed to schedule teleport safety check at %s: %s", location, throwable.getMessage());
            future.complete(Attempt.failure(TeleportFailureReason.TELEPORT_FAILED_EXCEPTION));
        }
        return AsyncAttempt.fromFuture(future);
    }

    private AsyncAttemptsAggregate<Void, TeleportFailureReason> doAsyncTeleportOnEntityThread(
            @NotNull Entity teleportee,
            @NotNull Location location,
            @NotNull String localTeleporterName,
            @Nullable String teleporteePlayerName
    ) {
        CompletableFuture<AttemptsAggregate<Void, TeleportFailureReason>> future = new CompletableFuture<>();
        boolean scheduled = scheduler.runEntity(teleportee, () -> {
            try {
                if (teleporteePlayerName != null) {
                    this.teleportQueue.addToQueue(localTeleporterName, teleporteePlayerName);
                }
                doAsyncTeleport(teleportee, location).toCompletableFuture()
                        .whenComplete((aggregate, throwable) -> {
                            if (throwable != null) {
                                Logging.warning("Failed to teleport %s to %s: %s",
                                        teleportee.getName(), location, throwable.getMessage());
                                future.complete(AttemptsAggregate.allOf(Attempt.failure(
                                        TeleportFailureReason.TELEPORT_FAILED_EXCEPTION)));
                                return;
                            }
                            future.complete(aggregate);
                        });
            } catch (Throwable throwable) {
                Logging.warning("Failed to prepare teleport for %s to %s: %s",
                        teleportee.getName(), location, throwable.getMessage());
                throwable.printStackTrace();
                future.complete(AttemptsAggregate.allOf(Attempt.failure(
                        TeleportFailureReason.TELEPORT_FAILED_EXCEPTION)));
            }
        });
        if (!scheduled) {
            future.complete(AttemptsAggregate.allOf(Attempt.failure(TeleportFailureReason.TELEPORT_FAILED)));
        }
        return AsyncAttemptsAggregate.fromFuture(future);
    }

    private AsyncAttemptsAggregate<Void, TeleportFailureReason> doAsyncTeleport(
            @NotNull Entity teleportee,
            @NotNull Location location
    ) {
        if (passengerMode.isDismountVehicle() && teleportee.isInsideVehicle()) {
            Entity vehicle = teleportee.getVehicle();
            if (vehicle != null) {
                return doVehicleTeleport(teleportee, location, vehicle);
            }
        }

        List<Entity> passengers = teleportee.getPassengers();
        if (passengerMode.isDismountPassengers() && !passengers.isEmpty()) {
            passengers.forEach(teleportee::removePassenger);
            if (passengerMode.isPassengersFollow()) {
                return doPassengersTeleport(teleportee, location, passengers);
            }
        }

        return AsyncAttemptsAggregate.allOf(doSingleTeleport(teleportee, location));
    }

    private AsyncAttemptsAggregate<Void, TeleportFailureReason> doVehicleTeleport(
            @NotNull Entity teleportee,
            @NotNull Location location,
            @NotNull Entity vehicle
    ) {
        if (passengerMode.isVehicleFollow()) {
            return doPassengersTeleport(vehicle, location, vehicle.getPassengers());
        }
        teleportee.leaveVehicle();
        return doAsyncTeleport(teleportee, location);
    }

    private AsyncAttemptsAggregate<Void, TeleportFailureReason> doPassengersTeleport(
            @NotNull Entity teleportee,
            @NotNull Location location,
            @NotNull List<Entity> passengers
    ) {
        List<Entity> toTeleport = new ArrayList<>(passengers);
        toTeleport.addFirst(teleportee);

        return AsyncAttemptsAggregate.allOfAggregate(toTeleport.stream()
                        .map(passenger -> doAsyncTeleport(passenger, location))
                        .toList())
                .onSuccess(() -> scheduler.runEntity(teleportee, () -> {
                    passengers.forEach(teleportee::addPassenger);
                    Logging.finer("Mounted %d passengers to %s", passengers.size(), teleportee.getName());
                }));
    }

    private AsyncAttempt<Void, TeleportFailureReason> doSingleTeleport(
            @NotNull Entity teleportee,
            @NotNull Location location
    ) {
        return AsyncAttempt.of(teleportee.teleportAsync(location), exception -> {
            Logging.warning("Failed to teleport %s to %s: %s",
                    teleportee.getName(), location, exception.getMessage());
            return Attempt.failure(TeleportFailureReason.TELEPORT_FAILED_EXCEPTION);
        }).mapAttempt(success -> {
            if (success) {
                applyPostTeleportVelocity(teleportee);
                Logging.finer("Teleported async %s to %s", teleportee.getName(), location);
                return Attempt.success(null);
            }
            Logging.warning("Failed to async teleport %s to %s", teleportee.getName(), location);
            return Attempt.failure(TeleportFailureReason.TELEPORT_FAILED);
        });
    }

    private void applyPostTeleportVelocity(@NotNull Entity teleportee) {
        locationOrDestination.peek(destination ->
                destination.getVelocity(teleportee).peek(velocity ->
                        scheduler.runEntityLater(teleportee, () -> teleportee.setVelocity(velocity), 1L)));
    }
}
