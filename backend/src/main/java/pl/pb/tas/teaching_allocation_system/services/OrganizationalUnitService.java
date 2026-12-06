package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitDetail;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitNode;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitParentSummary;
import pl.pb.tas.teaching_allocation_system.models.UpdateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;

/**
 * Management of the organizational hierarchy: faculty -> department -> division.
 */
@Service
@Transactional(readOnly = true)
public class OrganizationalUnitService {

    private final OrganizationalUnitRepository unitRepository;
    private final EmploymentRepository employmentRepository;
    private final Clock clock;

    public OrganizationalUnitService(OrganizationalUnitRepository unitRepository,
            EmploymentRepository employmentRepository, Clock clock) {
        this.unitRepository = unitRepository;
        this.employmentRepository = employmentRepository;
        this.clock = clock;
    }

    /**
     * Lists organizational units in tree or flat view using a single database query.
     */
    public List<OrganizationalUnitNode> getUnits(String view, UnitType type, Boolean active) {
        boolean treeView = parseView(view);

        List<OrganizationalUnit> allUnits = unitRepository.findAllWithParentOrderByNameAsc();
        List<OrganizationalUnit> filtered = allUnits.stream()
                .filter(u -> type == null || u.getUnitType() == type)
                .filter(u -> active == null || u.isActive() == active)
                .toList();

        if (!treeView) {
            return filtered.stream()
                    .map(u -> toFlatNode(u))
                    .toList();
        }
        return buildTree(filtered);
    }

    public OrganizationalUnitDetail getUnit(Long id) {
        OrganizationalUnit unit = requireUnit(id);
        return toDetail(unit);
    }

    @Transactional
    public OrganizationalUnitDetail createUnit(CreateOrganizationalUnitRequest request) {
        String normalizedUsosId = blankToNull(request.usosId());
        assertUniqueUsosId(null, normalizedUsosId);

        OrganizationalUnit parent = request.parentId() == null ? null : requireParent(request.parentId());
        validateParentHierarchy(request.unitType(), parent);
        if (parent != null && !parent.isActive()) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Cannot create an active unit under an inactive parent unit.");
        }

        OrganizationalUnit unit = new OrganizationalUnit(request.unitType(), request.name().trim(), parent);
        unit.setShortName(blankToNull(request.shortName()));
        unit.setUsosId(normalizedUsosId);
        unit.setActive(true);

        OrganizationalUnit saved = unitRepository.save(unit);
        return toDetail(saved);
    }

    @Transactional
    public OrganizationalUnitDetail updateUnit(Long id, UpdateOrganizationalUnitRequest request) {
        OrganizationalUnit unit = requireUnit(id);

        UnitType targetType = request.unitType() == null ? unit.getUnitType() : request.unitType();
        if (targetType != unit.getUnitType() && unitRepository.existsByParentId(id)) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Cannot change the type of an organizational unit that has child units.");
        }

        OrganizationalUnit newParent = null;
        if (request.parentId() != null) {
            if (request.parentId().equals(id)) {
                throw new ApplicationException(ErrorCode.CONFLICT,
                        "An organizational unit cannot be its own parent.");
            }
            newParent = requireParent(request.parentId());
            // Check cycles BEFORE parent type rules so moving e.g. a department under its own division yields 409.
            assertNoCycle(unit, newParent);
        }

        validateParentHierarchy(targetType, newParent);
        if (newParent != null && unit.isActive() && !newParent.isActive()) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Cannot move an active unit under an inactive parent unit.");
        }

        String normalizedUsosId = blankToNull(request.usosId());
        assertUniqueUsosId(id, normalizedUsosId);

        unit.setUnitType(targetType);
        unit.setName(request.name().trim());
        unit.setShortName(blankToNull(request.shortName()));
        unit.setUsosId(normalizedUsosId);
        unit.setParent(newParent);

        OrganizationalUnit saved = unitRepository.saveAndFlush(unit);
        return toDetail(saved);
    }

    @Transactional
    public OrganizationalUnitDetail deactivateUnit(Long id) {
        OrganizationalUnit unit = requireUnit(id);
        if (!unit.isActive()) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Organizational unit " + id + " is already inactive.");
        }
        if (unitRepository.existsByParentIdAndActiveTrue(id)) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Cannot deactivate an organizational unit that has active child units.");
        }
        long currentEmployments = employmentRepository.countActiveByUnitIdOn(id, LocalDate.now(clock));
        if (currentEmployments > 0) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Cannot deactivate an organizational unit that has current employments.");
        }

        unit.setActive(false);
        OrganizationalUnit saved = unitRepository.saveAndFlush(unit);
        return toDetail(saved, 0L);
    }

    @Transactional
    public OrganizationalUnitDetail activateUnit(Long id) {
        OrganizationalUnit unit = requireUnit(id);
        if (unit.isActive()) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Organizational unit " + id + " is already active.");
        }
        if (unit.getParent() != null && !unit.getParent().isActive()) {
            throw new ApplicationException(ErrorCode.CONFLICT,
                    "Cannot activate an organizational unit whose parent unit is inactive.");
        }

        unit.setActive(true);
        OrganizationalUnit saved = unitRepository.saveAndFlush(unit);
        return toDetail(saved);
    }

    private OrganizationalUnit requireUnit(Long id) {
        return unitRepository.findWithParentById(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
                        "Organizational unit " + id + " does not exist."));
    }

    private OrganizationalUnit requireParent(Long parentId) {
        return unitRepository.findWithParentById(parentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
                        "Parent organizational unit " + parentId + " does not exist."));
    }

    private void assertNoCycle(OrganizationalUnit movingUnit, OrganizationalUnit candidateParent) {
        Set<Long> visited = new HashSet<>();
        OrganizationalUnit cursor = candidateParent;
        while (cursor != null) {
            if (cursor.getId().equals(movingUnit.getId())) {
                throw new ApplicationException(ErrorCode.CONFLICT,
                        "Moving this unit under the selected parent would create a cycle.");
            }
            if (!visited.add(cursor.getId())) {
                break;
            }
            cursor = cursor.getParent();
        }
    }

    private static void validateParentHierarchy(UnitType unitType, OrganizationalUnit parent) {
        switch (unitType) {
            case FACULTY -> {
                if (parent != null) {
                    throw ApplicationException.invalidField("parentId", "InvalidParentType",
                            "A faculty (FACULTY) cannot have a parent unit.");
                }
            }
            case DEPARTMENT -> {
                if (parent == null || parent.getUnitType() != UnitType.FACULTY) {
                    String actual = parent == null ? "none" : parent.getUnitType().name();
                    throw ApplicationException.invalidField("parentId", "InvalidParentType",
                            "A department (DEPARTMENT) must have a parent of type FACULTY, got: " + actual + ".");
                }
            }
            case DIVISION -> {
                if (parent == null || parent.getUnitType() != UnitType.DEPARTMENT) {
                    String actual = parent == null ? "none" : parent.getUnitType().name();
                    throw ApplicationException.invalidField("parentId", "InvalidParentType",
                            "A division (DIVISION) must have a parent of type DEPARTMENT, got: " + actual + ".");
                }
            }
        }
    }

    private void assertUniqueUsosId(Long currentId, String normalizedUsosId) {
        if (normalizedUsosId == null) {
            return;
        }
        unitRepository.findByUsosId(normalizedUsosId)
                .filter(other -> !other.getId().equals(currentId))
                .ifPresent(other -> {
                    throw new ApplicationException(ErrorCode.CONFLICT,
                            "Organizational unit with USOS id " + normalizedUsosId + " already exists.");
                });
    }

    private static boolean parseView(String view) {
        if (view == null || view.equalsIgnoreCase("tree")) {
            return true;
        }
        if (view.equalsIgnoreCase("flat")) {
            return false;
        }
        throw ApplicationException.invalidField("view", "AllowedValues",
                "view must be either 'tree' or 'flat'");
    }

    private static List<OrganizationalUnitNode> buildTree(List<OrganizationalUnit> units) {
        Set<Long> includedIds = new HashSet<>(units.size());
        for (OrganizationalUnit unit : units) {
            includedIds.add(unit.getId());
        }

        List<OrganizationalUnit> roots = new ArrayList<>();
        Map<Long, List<OrganizationalUnit>> childrenByParentId = new HashMap<>();

        for (OrganizationalUnit unit : units) {
            Long parentId = parentIdOf(unit);
            if (parentId != null && includedIds.contains(parentId)) {
                childrenByParentId.computeIfAbsent(parentId, k -> new ArrayList<>()).add(unit);
            } else {
                roots.add(unit);
            }
        }

        return roots.stream()
                .map(root -> toTreeNode(root, childrenByParentId, new HashSet<>()))
                .toList();
    }

    private static OrganizationalUnitNode toTreeNode(OrganizationalUnit unit,
            Map<Long, List<OrganizationalUnit>> childrenByParentId, Set<Long> path) {
        List<OrganizationalUnitNode> childNodes = List.of();
        if (path.add(unit.getId())) {
            List<OrganizationalUnit> directChildren = childrenByParentId.getOrDefault(unit.getId(), List.of());
            childNodes = directChildren.stream()
                    .map(child -> toTreeNode(child, childrenByParentId, path))
                    .toList();
            path.remove(unit.getId());
        }
        return new OrganizationalUnitNode(
                unit.getId(),
                unit.getUnitType(),
                unit.getName(),
                unit.getShortName(),
                unit.getUsosId(),
                unit.isActive(),
                parentIdOf(unit),
                childNodes);
    }

    private static OrganizationalUnitNode toFlatNode(OrganizationalUnit unit) {
        return new OrganizationalUnitNode(
                unit.getId(),
                unit.getUnitType(),
                unit.getName(),
                unit.getShortName(),
                unit.getUsosId(),
                unit.isActive(),
                parentIdOf(unit),
                null);
    }

    private OrganizationalUnitDetail toDetail(OrganizationalUnit unit) {
        long currentEmployments = employmentRepository.countActiveByUnitIdOn(unit.getId(), LocalDate.now(clock));
        return toDetail(unit, currentEmployments);
    }

    private static OrganizationalUnitDetail toDetail(OrganizationalUnit unit, long currentEmployments) {
        OrganizationalUnit parent = unit.getParent();
        OrganizationalUnitParentSummary parentSummary = parent == null ? null
                : new OrganizationalUnitParentSummary(
                        parent.getId(), parent.getUnitType(), parent.getName(), parent.getShortName());
        return new OrganizationalUnitDetail(
                unit.getId(),
                unit.getUnitType(),
                unit.getName(),
                unit.getShortName(),
                unit.getUsosId(),
                unit.isActive(),
                parentSummary,
                currentEmployments);
    }

    private static Long parentIdOf(OrganizationalUnit unit) {
        return unit.getParent() == null ? null : unit.getParent().getId();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
