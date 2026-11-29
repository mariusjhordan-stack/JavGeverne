package com.cronos.catalog.application.dto;

import java.math.BigDecimal;
import java.util.List;

/** basic = answered by the rules of the store, without the language model. */
public record AdvisorReply(String reply, List<Recommendation> products, boolean basic) {

    public record Recommendation(String id, String name, String brandName, BigDecimal price, String currency, String imageUrl) {}
}
