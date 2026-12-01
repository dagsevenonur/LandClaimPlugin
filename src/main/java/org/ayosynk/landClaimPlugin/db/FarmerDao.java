package org.ayosynk.landClaimPlugin.db;

import org.ayosynk.landClaimPlugin.models.ClaimFarmer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface FarmerDao {

    void createTables();

    CompletableFuture<Map<UUID, ClaimFarmer>> loadAllFarmers();

    CompletableFuture<Void> saveFarmer(ClaimFarmer farmer);

    void saveFarmerSync(ClaimFarmer farmer);

    CompletableFuture<Void> deleteFarmer(UUID profileId);
}
