import { DurableObject } from "cloudflare:workers";
import { Challenge, handle } from "./core.mjs";

export class ChallengeState extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.challenge = new Challenge(ctx.storage, env);
  }

  async process(message) {
    return this.challenge.process(message);
  }
}

export default { fetch: handle };
