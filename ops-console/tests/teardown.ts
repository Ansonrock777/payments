import { spawnSync } from "node:child_process";

/** Playwright kills the stack on Windows without letting it clean up, so its database goes here. */
export default function removeDatabase() {
  spawnSync("docker", ["rm", "-f", "payments-console-db"]);
}
