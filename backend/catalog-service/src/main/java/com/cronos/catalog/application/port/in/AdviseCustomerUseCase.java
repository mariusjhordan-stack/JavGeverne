package com.cronos.catalog.application.port.in;

import com.cronos.catalog.application.dto.AdvisorReply;
import com.cronos.catalog.application.dto.ChatMessage;

import java.util.List;

/** Watch-buying advisor chat. */
public interface AdviseCustomerUseCase {

    /**
     * @param language shop language code (es, en, fr, de, it, pt, zh)
     * @param currency code the customer reads prices in (USD, PEN, EUR); prices are stored and charged in USD
     */
    AdvisorReply chat(List<ChatMessage> messages, String language, String currency);
}
