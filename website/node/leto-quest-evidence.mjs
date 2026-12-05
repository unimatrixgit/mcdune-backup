import { LETO_QUESTS } from '../control-panel/public/cp-v2/cp-v2-leto-quests.mjs';

const common = ['eventId', 'uuid', 'kind', 'server', 'occurredAt', 'dimension'];
const observations = new Map(LETO_QUESTS.map(quest => {
  const {server, dimension} = quest.executionRequirements.minecraft;
  return [quest.metric.replaceAll('-', '_'), Object.freeze({
    metric: quest.metric,
    server,
    dimension: dimension === 'END' ? 'THE_END' : dimension,
    target: quest.target,
    role: quest.npcRole ?? null,
  })];
}));

export function letoObservation(input) {
  if (!input || Array.isArray(input)) return null;
  const policy = observations.get(input.kind);
  if (!policy || input.server !== policy.server || input.dimension !== policy.dimension) return null;
  const fields = [...common, policy.role ? 'npcRole' : 'quantity'];
  if (Object.keys(input).length !== fields.length || fields.some(field => !Object.hasOwn(input, field))) return null;
  if (policy.role) return input.npcRole === policy.role ? {metric: policy.metric, quantity: 1} : null;
  if (!Number.isSafeInteger(input.quantity) || input.quantity < 1 || input.quantity > policy.target) return null;
  return {metric: policy.metric, quantity: input.quantity};
}
