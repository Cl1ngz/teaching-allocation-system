package pl.pb.tas.teaching_allocation_system.services;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Convention from SF-59: every service that uses the database has
 * {@code @Transactional(readOnly = true)} on the class, so no method reads without a
 * transaction, and only writing methods override it with {@code @Transactional}.
 * A service "uses the database" when its constructor takes a Spring Data repository or a
 * class annotated with {@code @Repository}. No Spring context and no database needed.
 */
class ServiceTransactionConventionTest {

	private static final String SERVICES_PACKAGE = "pl.pb.tas.teaching_allocation_system.services";

	@Test
	@DisplayName("Services using the database are read-only transactional by default")
	void databaseServicesHaveReadOnlyTransactionOnClass() {
		List<Class<?>> services = databaseServices();

		assertThat(services).as("services using the database").isNotEmpty();
		assertThat(services)
				.filteredOn(service -> {
					Transactional tx = service.getAnnotation(Transactional.class);
					return tx == null || !tx.readOnly();
				})
				.as("services without @Transactional(readOnly = true) on the class")
				.isEmpty();
	}

	@Test
	@DisplayName("Methods do not repeat the read-only default; they only override it for writes")
	void methodsDoNotRepeatReadOnly() {
		List<String> redundant = databaseServices().stream()
				.flatMap(service -> Arrays.stream(service.getDeclaredMethods())
						.filter(method -> Modifier.isPublic(method.getModifiers()))
						.filter(ServiceTransactionConventionTest::isReadOnlyOnMethod)
						.map(method -> service.getSimpleName() + "." + method.getName()))
				.toList();

		assertThat(redundant).as("methods with a redundant @Transactional(readOnly = true)").isEmpty();
	}

	private static boolean isReadOnlyOnMethod(Method method) {
		Transactional tx = method.getAnnotation(Transactional.class);
		return tx != null && tx.readOnly();
	}

	private static List<Class<?>> databaseServices() {
		ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(Service.class));
		return scanner.findCandidateComponents(SERVICES_PACKAGE).stream()
								.<Class<?>>map(definition -> ClassUtils.resolveClassName(definition.getBeanClassName(), null))
				.filter(ServiceTransactionConventionTest::usesDatabase)
				.toList();
	}

	private static boolean usesDatabase(Class<?> service) {
		return Arrays.stream(service.getDeclaredConstructors())
				.map(Constructor::getParameterTypes)
				.flatMap(Arrays::stream)
				// Spring Data's Repository interface and the @Repository annotation share a name, so both are written in full.
				.anyMatch(type -> org.springframework.data.repository.Repository.class.isAssignableFrom(type)
						|| type.isAnnotationPresent(org.springframework.stereotype.Repository.class));
	}
}
