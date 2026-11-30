/**
 * Use cases and business rules: championship life cycle, teams, matches, votes, news, accounts and profiles. The
 * services know nothing about screens or storage; they work through the {@link alphasport.persistence}
 * interfaces and report rule violations with {@link alphasport.service.ReglaNegocioException}.
 */
package alphasport.service;
