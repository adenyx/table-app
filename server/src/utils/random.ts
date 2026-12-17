import { randomInt } from "node:crypto";

const ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

/** Random Latin-letter string with length in [minLen, maxLen] (inclusive). */
export function randomString(minLen: number, maxLen: number): string {
  const length = randomInt(minLen, maxLen + 1);
  let result = "";
  for (let i = 0; i < length; i++) {
    result += ALPHABET[randomInt(ALPHABET.length)];
  }
  return result;
}
