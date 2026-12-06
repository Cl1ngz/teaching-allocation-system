package pl.pb.tas.teaching_allocation_system.services;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.ClosePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.CreatePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.PensumRuleResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.PensumRule;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.repositories.PensumRuleRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;

/**
 * Management of annual teaching load (pensum) rules versioned in time.
 */
@Service
@Transactional(readOnly = true)
public class PensumRuleService {

    static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc("position.id"),
            Sort.Order.asc("employeeGroup"),
            Sort.Order.asc("employmentType"),
            Sort.Order.desc("validFrom"),
            Sort.Order.desc("id"));

    private final PensumRuleRepository pensumRuleRepository;
    private final PositionRepository positionRepository;

    public PensumRuleService(PensumRuleRepository pensumRuleRepository, PositionRepository positionRepository) {
        this.pensumRuleRepository = pensumRuleRepository;
        this.positionRepository = positionRepository;
    }

    public List<PensumRuleResponse> getRules(LocalDate validOn, Long positionId,
            EmployeeGroup employeeGroup, EmploymentType employmentType) {
        Specification<PensumRule> spec = (root, query, cb) -> {
            if (query != null && query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("position", JoinType.INNER);
            }
            List<Predicate> predicates = new ArrayList<>();
            if (validOn != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("validFrom"), validOn));
                predicates.add(cb.or(
                        cb.isNull(root.get("validTo")),
                        cb.greaterThanOrEqualTo(root.get("validTo"), validOn)));
            }
            if (positionId != null) {
                predicates.add(cb.equal(root.get("position").get("id"), positionId));
            }
            if (employeeGroup != null) {
                predicates.add(cb.equal(root.get("employeeGroup"), employeeGroup));
            }
            if (employmentType != null) {
                predicates.add(cb.equal(root.get("employmentType"), employmentType));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        return pensumRuleRepository.findAll(spec, DEFAULT_SORT).stream()
                .map(PensumRuleService::toResponse)
                .toList();
    }

    @Transactional
    public PensumRuleResponse createRule(CreatePensumRuleRequest request) {
        if (request.validTo() != null && request.validTo().isBefore(request.validFrom())) {
            throw ApplicationException.invalidField("validTo", "ValidPeriod",
                    "validTo must be on or after validFrom");
        }

        Position position = positionRepository.findById(request.positionId())
                   .orElseThrow(() -> ApplicationException.invalidField("positionId", "Exists",
                        "position does not exist"));

        List<PensumRule> existing = pensumRuleRepository
                .findByPositionIdAndEmployeeGroupAndEmploymentTypeOrderByValidFromAsc(
                        request.positionId(), request.employeeGroup(), request.employmentType());

        for (PensumRule other : existing) {
            if (periodsOverlap(request.validFrom(), request.validTo(), other.getValidFrom(), other.getValidTo())) {
                throw new ApplicationException(ErrorCode.CONFLICT,
                        "The pensum rule overlaps an existing rule for the same position, employee group and employment type.");
            }
        }

        PensumRule saved = pensumRuleRepository.save(new PensumRule(
                position,
                request.employeeGroup(),
                request.employmentType(),
                request.annualHours(),
                request.validFrom(),
                request.validTo()));
        return toResponse(saved);
    }

    @Transactional
    public PensumRuleResponse closeRule(Long id, ClosePensumRuleRequest request) {
        PensumRule rule = pensumRuleRepository.findById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND, "Pensum rule not found."));

        if (rule.getValidTo() != null) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "The pensum rule is already closed. Create a new rule instead of editing a closed one.");
        }
        if (request.validTo().isBefore(rule.getValidFrom())) {
            throw ApplicationException.invalidField("validTo", "ValidPeriod",
                    "validTo must be on or after validFrom");
        }

        rule.setValidTo(request.validTo());
        PensumRule saved = pensumRuleRepository.save(rule);
        return toResponse(saved);
    }

    static boolean periodsOverlap(LocalDate fromA, LocalDate toA, LocalDate fromB, LocalDate toB) {
        boolean aEndsBeforeBStarts = toA != null && toA.isBefore(fromB);
        boolean bEndsBeforeAStarts = toB != null && toB.isBefore(fromA);
        return !aEndsBeforeBStarts && !bEndsBeforeAStarts;
    }

    private static PensumRuleResponse toResponse(PensumRule rule) {
        Position position = rule.getPosition();
        return new PensumRuleResponse(
                rule.getId(),
                position.getId(),
                position.getCode(),
                position.getName(),
                rule.getEmployeeGroup(),
                rule.getEmploymentType(),
                rule.getAnnualHours(),
                rule.getValidFrom(),
                rule.getValidTo());
    }
}
