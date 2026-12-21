import { RecordView } from './components/RecordView';
import { SearchPage } from './components/SearchPage';
import { followInternal } from './components/ResultCard';
import { useRoute } from './router';

export function App() {
  const route = useRoute();
  return (
    <>
      <a className="skip-link" href="#main">
        Skip to main content
      </a>
      <header className="site-header">
        <div className="page">
          <a className="wordmark" href="/" onClick={followInternal}>
            <span className="wordmark__spine" aria-hidden="true" />
            shelfmark
          </a>
        </div>
      </header>
      <main id="main" className="page" tabIndex={-1}>
        {route.view === 'record' ? (
          <RecordView key={`${route.source}/${route.id}`} source={route.source} id={route.id} />
        ) : (
          <SearchPage query={route.query} sources={route.sources} page={route.page} />
        )}
      </main>
      <footer className="site-footer">
        <div className="page">
          <p>
            Catalog data comes from the Library of Congress and Open Library, searched live. OAKTrust records are
            harvested over OAI-PMH. shelfmark is an independent project and is not affiliated with these
            institutions.
          </p>
          <p>
            <a href="/swagger-ui.html">API documentation</a>
          </p>
        </div>
      </footer>
    </>
  );
}
