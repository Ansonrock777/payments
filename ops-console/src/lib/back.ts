/** The list that a person came from, with its filter, so that "back" goes to exactly that list. */
export const cameFrom = { href: "/", words: "Payments", opened: "" };

export function rememberList(href: string, words: string) {
  Object.assign(cameFrom, { href, words });
}
