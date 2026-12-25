package com.sattva.util;

import com.sattva.model.Shop;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ShopAddress {
    private ShopAddress() {}

    public static String format(Shop shop) {
        if (shop == null) return "";
        return Stream.of(shop.getStreet(), shop.getCity(), shop.getState(), shop.getPincode(), shop.getCountry())
                .filter(Objects::nonNull).map(String::trim).filter(part -> !part.isEmpty())
                .collect(Collectors.joining(", "));
    }
}