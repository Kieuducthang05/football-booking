package com.footballbooking.stadium.infrastructure;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Repository;

import com.footballbooking.field.domain.FieldType;
import com.footballbooking.stadium.api.PublicStadiumSummaryResponse;
import com.footballbooking.stadium.application.PublicStadiumSearchCriteria;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

@Repository
public class PublicStadiumSearchRepository {

	private static final Map<String, String> SORT_COLUMNS = Map.of(
			"name", "LOWER(s.name)",
			"city", "LOWER(s.city)",
			"district", "LOWER(s.district)",
			"createdAt", "s.created_at",
			"minPrice", "min_price");

	private final EntityManager entityManager;

	public PublicStadiumSearchRepository(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	public SearchResult search(PublicStadiumSearchCriteria criteria) {
		Map<String, Object> parameters = new LinkedHashMap<>();
		String whereClause = buildWhereClause(criteria, parameters);

		Query countQuery = entityManager.createNativeQuery(
				"SELECT COUNT(*) FROM stadiums s " + whereClause);
		setParameters(countQuery, parameters);
		long totalElements = ((Number) countQuery.getSingleResult()).longValue();

		String priceDateJoin = "";
		if (criteria.date() != null) {
			priceDateJoin = """
					 AND p_summary.day_of_week = :dayOfWeek
					 AND p_summary.effective_from <= :searchDate
					 AND (p_summary.effective_to IS NULL OR p_summary.effective_to >= :searchDate)
					""";
		}

		String sortColumn = SORT_COLUMNS.get(criteria.sortProperty());
		String sortDirection = criteria.ascending() ? "ASC" : "DESC";
		String dataSql = """
				SELECT s.id,
				       s.name,
				       s.address,
				       s.ward,
				       s.district,
				       s.city,
				       s.latitude,
				       s.longitude,
				       s.phone,
				       STRING_AGG(DISTINCT f_summary.field_type, ',' ORDER BY f_summary.field_type) AS field_types,
				       MIN(p_summary.price_per_hour) AS min_price
				FROM stadiums s
				LEFT JOIN fields f_summary
				       ON f_summary.stadium_id = s.id
				      AND f_summary.status = 'ACTIVE'
				LEFT JOIN field_prices p_summary
				       ON p_summary.field_id = f_summary.id
				      AND p_summary.status = 'ACTIVE'
				""" + priceDateJoin
				+ whereClause
				+ " GROUP BY s.id ORDER BY " + sortColumn + " " + sortDirection
				+ ("minPrice".equals(criteria.sortProperty()) ? " NULLS LAST" : "")
				+ ", s.id ASC";

		Query dataQuery = entityManager.createNativeQuery(dataSql);
		setParameters(dataQuery, parameters);
		dataQuery.setFirstResult(criteria.page() * criteria.size());
		dataQuery.setMaxResults(criteria.size());

		@SuppressWarnings("unchecked")
		List<Object[]> rows = dataQuery.getResultList();
		List<PublicStadiumSummaryResponse> content = rows.stream()
				.map(this::mapSummary)
				.toList();
		return new SearchResult(content, totalElements);
	}

	private String buildWhereClause(
			PublicStadiumSearchCriteria criteria,
			Map<String, Object> parameters) {
		StringBuilder where = new StringBuilder(" WHERE s.status = 'ACTIVE'");
		if (criteria.keyword() != null) {
			where.append("""
					 AND (LOWER(s.name) LIKE :keyword
					      OR LOWER(s.address) LIKE :keyword
					      OR LOWER(s.ward) LIKE :keyword
					      OR LOWER(s.district) LIKE :keyword
					      OR LOWER(s.city) LIKE :keyword)
					""");
			parameters.put("keyword", "%" + criteria.keyword().toLowerCase(Locale.ROOT) + "%");
		}
		if (criteria.city() != null) {
			where.append(" AND LOWER(s.city) = :city");
			parameters.put("city", criteria.city().toLowerCase(Locale.ROOT));
		}
		if (criteria.district() != null) {
			where.append(" AND LOWER(s.district) = :district");
			parameters.put("district", criteria.district().toLowerCase(Locale.ROOT));
		}

		boolean hasPriceCriteria = criteria.minPrice() != null
				|| criteria.maxPrice() != null
				|| criteria.date() != null;
		if (criteria.fieldType() != null && !hasPriceCriteria) {
			where.append("""
					 AND EXISTS (
					     SELECT 1 FROM fields f_type
					     WHERE f_type.stadium_id = s.id
					       AND f_type.status = 'ACTIVE'
					       AND f_type.field_type = :fieldType)
					""");
			parameters.put("fieldType", criteria.fieldType().name());
		}

		if (hasPriceCriteria) {
			where.append("""
					 AND EXISTS (
					     SELECT 1
					     FROM fields f_filter
					     JOIN field_prices p_filter ON p_filter.field_id = f_filter.id
					     WHERE f_filter.stadium_id = s.id
					       AND f_filter.status = 'ACTIVE'
					       AND p_filter.status = 'ACTIVE'
					""");
			if (criteria.fieldType() != null) {
				where.append(" AND f_filter.field_type = :fieldType");
				parameters.put("fieldType", criteria.fieldType().name());
			}
			if (criteria.minPrice() != null) {
				where.append(" AND p_filter.price_per_hour >= :minPrice");
				parameters.put("minPrice", criteria.minPrice());
			}
			if (criteria.maxPrice() != null) {
				where.append(" AND p_filter.price_per_hour <= :maxPrice");
				parameters.put("maxPrice", criteria.maxPrice());
			}
			if (criteria.date() != null) {
				where.append("""
						 AND p_filter.day_of_week = :dayOfWeek
						 AND p_filter.effective_from <= :searchDate
						 AND (p_filter.effective_to IS NULL OR p_filter.effective_to >= :searchDate)
						""");
				parameters.put("dayOfWeek", criteria.date().getDayOfWeek().name());
				parameters.put("searchDate", criteria.date());
			}
			where.append(")");
		}

		if (criteria.date() != null) {
			where.append("""
					 AND EXISTS (
					     SELECT 1 FROM stadium_operating_hours hours
					     WHERE hours.stadium_id = s.id
					       AND hours.day_of_week = :dayOfWeek
					       AND hours.is_closed = FALSE)
					""");
		}
		return where.toString();
	}

	private PublicStadiumSummaryResponse mapSummary(Object[] row) {
		List<FieldType> fieldTypes = new ArrayList<>();
		if (row[9] != null && !row[9].toString().isBlank()) {
			fieldTypes.addAll(Arrays.stream(row[9].toString().split(","))
					.map(FieldType::valueOf)
					.toList());
		}
		return new PublicStadiumSummaryResponse(
				((Number) row[0]).longValue(),
				(String) row[1],
				(String) row[2],
				(String) row[3],
				(String) row[4],
				(String) row[5],
				(BigDecimal) row[6],
				(BigDecimal) row[7],
				(String) row[8],
				fieldTypes,
				(BigDecimal) row[10]);
	}

	private void setParameters(Query query, Map<String, Object> parameters) {
		parameters.forEach(query::setParameter);
	}

	public record SearchResult(
			List<PublicStadiumSummaryResponse> content,
			long totalElements) {
	}
}
