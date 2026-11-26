import messages from "../../messages/en.json";

export default function Home() {
  return (
    <main className="flex flex-1 flex-col items-center justify-center gap-4 p-8">
      <h1 className="text-3xl font-semibold">{messages.home.title}</h1>
      <p className="max-w-md text-center">{messages.home.body}</p>
    </main>
  );
}
