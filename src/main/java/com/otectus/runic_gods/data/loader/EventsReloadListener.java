package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.otectus.runic_gods.data.EventDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import java.util.Optional;

public class EventsReloadListener extends RunicGodsJsonLoader<EventDefinition> {
    public EventsReloadListener(Gson gson) {
        super(gson, "runic_gods/events", "event");
    }

    @Override
    protected Optional<EventDefinition> parse(ResourceLocation location, com.google.gson.JsonObject json) {
        return EventDefinition.fromJson(location, json);
    }

    @Override
    protected void onApply(Map<ResourceLocation, EventDefinition> data) {
        RunicGodsDataManager.setEvents(data);
    }
}
