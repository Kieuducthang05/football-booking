package com.footballbooking.pricing.infrastructure;

import java.math.BigDecimal;

public interface FieldSlotPriceRangeProjection {

	Long getFieldId();

	BigDecimal getMinPrice();

	BigDecimal getMaxPrice();
}
